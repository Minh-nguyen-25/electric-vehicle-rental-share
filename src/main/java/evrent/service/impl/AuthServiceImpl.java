package evrent.service.impl;

import evrent.dto.*;
import evrent.entity.Profile;
import evrent.entity.UserProvider;
import evrent.enums.Role;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.UserProviderRepository;
import evrent.security.JwtService;
import evrent.security.SecurityUtils;
import evrent.service.AuthService;
import evrent.service.EmailService;
import evrent.service.OAuthProviderService;
import evrent.service.OtpService;
import evrent.service.PendingRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long JWT_EXPIRES_IN_DAYS = 7;

    private final ProfileRepository profileRepository;
    private final UserProviderRepository userProviderRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityUtils securityUtils;
    private final EmailService emailService;
    private final OAuthProviderService oAuthProviderService;
    private final OtpService otpService;
    private final PendingRegistrationService pendingRegistrationService;

    @Override
    public AuthResponse registerWithPhone(RegisterWithPhoneRequest request) {
        String email = normalizeEmail(request.getEmail());

        // 1. Kiểm tra trùng trong DB
        if (profileRepository.existsByPhone(request.getPhone())) {
            throw new BadRequestException("Số điện thoại này đã được đăng ký. Vui lòng sử dụng SĐT khác.");
        }
        if (profileRepository.existsByEmail(email)) {
            throw new BadRequestException("Email này đã được đăng ký. Vui lòng đăng nhập hoặc sử dụng email khác.");
        }

        // 2. Sinh OTP và tạo pending registration
        String otpCode = ((OtpServiceImpl) otpService).generateSixDigitCode();
        PendingRegistration pending = new PendingRegistration(
                request.getFullName(),
                request.getPhone(),
                email,
                passwordEncoder.encode(request.getPassword()),
                request.getRole() != null ? request.getRole() : Role.USER,
                otpCode
        );

        // 3. Lưu vào Redis (Chặn 409 nếu email đang pending)
        pendingRegistrationService.savePending(pending);

        // 4. Gửi email
        emailService.sendEmailVerificationCode(email, otpCode);

        // 5. Trả về null token - Frontend chuyển sang màn hình nhập OTP
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Profile profile = profileRepository.findByEmail(normalizeEmail(request.getUsername()))
                .or(() -> profileRepository.findByPhone(request.getUsername()))
                .orElseThrow(() -> new BadRequestException("Sai email/số điện thoại hoặc mật khẩu. Vui lòng kiểm tra lại."));

        if (profile.getPasswordHash() == null || !passwordEncoder.matches(request.getPassword(), profile.getPasswordHash())) {
            throw new BadRequestException("Sai email/số điện thoại hoặc mật khẩu. Vui lòng kiểm tra lại.");
        }
        if (!Boolean.TRUE.equals(profile.getEmailVerified())) {
            throw new BadRequestException("Email chưa được xác thực. Vui lòng kiểm tra hộp thư và nhập mã OTP.");
        }

        return buildAuthResponse(profile);
    }

    @Override
    public AuthResponse verifyEmail(VerifyEmailRequest request) {
        String email = normalizeEmail(request.getEmail());

        // 1. Kiểm tra xem đây có phải tài khoản đã tồn tại trong DB chờ xác thực không (trường hợp cũ)
        // Nếu tài khoản đã có trong DB và emailVerified=true -> bỏ qua
        Profile existingProfile = profileRepository.findByEmail(email).orElse(null);
        if (existingProfile != null && Boolean.TRUE.equals(existingProfile.getEmailVerified())) {
            return buildAuthResponse(existingProfile);
        }

        // 2. Đọc thông tin đăng ký pending từ Redis
        PendingRegistration pending = pendingRegistrationService.findPending(email)
                .orElseThrow(() -> new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại."));

        // 3. Xác thực OTP (ném lỗi nếu sai/hết hạn/quá số lần)
        otpService.verifyOtp(email, request.getCode());

        // 4. OTP đúng -> Tạo Profile trong DB lần đầu tiên
        Profile profile = Profile.builder()
                .fullName(pending.getFullName())
                .phone(pending.getPhone())
                .email(pending.getEmail())
                .passwordHash(pending.getPasswordHash())
                .role(pending.getRole() != null ? pending.getRole() : Role.USER)
                .authProvider("LOCAL")
                .isVerified(false)
                .emailVerified(true) // Đã xác thực ngay khi tạo
                .build();
        Profile saved = profileRepository.save(profile);

        // 5. Ghi bản ghi provider
        userProviderRepository.save(UserProvider.builder()
                .profileId(saved.getId())
                .provider("LOCAL")
                .providerId(null)
                .build());

        // 6. Dọn sạch toàn bộ key Redis
        pendingRegistrationService.clearAll(email);

        // 7. Trả JWT ngay lập tức -> Frontend tự đăng nhập
        return buildAuthResponse(saved);
    }


    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        Profile profile = profileRepository.findByEmail(normalizeEmail(request.getEmail()))
                .orElseThrow(() -> new BadRequestException("Email này không tồn tại trong hệ thống."));

        String temporaryPassword = generateTemporaryPassword();
        profile.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        profile.setAuthProvider(profile.getAuthProvider() == null ? "LOCAL" : profile.getAuthProvider());
        profileRepository.save(profile);
        emailService.sendTemporaryPassword(profile.getEmail(), temporaryPassword);
    }

    @Override
    public void changePassword(ChangePasswordRequest request) {
        Profile profile = profileRepository.findById(securityUtils.currentProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));

        if (profile.getPasswordHash() == null || !passwordEncoder.matches(request.getCurrentPassword(), profile.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu hiện tại không đúng. Vui lòng kiểm tra lại.");
        }
        if (passwordEncoder.matches(request.getNewPassword(), profile.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu mới không được trùng với mật khẩu hiện tại.");
        }

        profile.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        profile.setAuthProvider(profile.getAuthProvider() == null ? "LOCAL" : profile.getAuthProvider());
        profileRepository.save(profile);
    }

    @Override
    public AuthResponse loginWithOAuth(OAuthLoginRequest request) {
        String provider = request.getProvider().trim().toUpperCase(Locale.ROOT);
        if (!provider.equals("GOOGLE") && !provider.equals("FACEBOOK")) {
            throw new BadRequestException("Nhà cung cấp OAuth không hợp lệ. Chỉ hỗ trợ Google hoặc Facebook.");
        }
        if ((request.getAccessToken() == null || request.getAccessToken().isBlank())
                && (request.getIdToken() == null || request.getIdToken().isBlank())) {
            throw new BadRequestException("Thiếu mã xác thực OAuth. Vui lòng thử lại.");
        }

        OAuthUserInfo userInfo = oAuthProviderService.loadUserInfo(provider, request);
        String email = normalizeEmail(userInfo.getEmail());
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Tài khoản OAuth không có email. Vui lòng sử dụng tài khoản có email.");
        }
        String providerId = userInfo.getProviderId();

        // ── LUỒNG ĐĂNG NHẬP OAUTH ──────────────────────────────────
        // 1. Check xem provider+providerId đã tồn tại trong user_providers chưa
        UserProvider existingLink = null;
        if (providerId != null && !providerId.isBlank()) {
            existingLink = userProviderRepository.findByProviderAndProviderId(provider, providerId).orElse(null);
        }

        if (existingLink != null) {
            // Đã link provider này rồi → lấy profile theo profileId và cho vào app
            Profile profile = profileRepository.findById(existingLink.getProfileId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));
            // Cập nhật avatar nếu có
            if (userInfo.getAvatarUrl() != null && !userInfo.getAvatarUrl().isBlank()) {
                profile.setAvatarUrl(userInfo.getAvatarUrl());
            }
            // Cho phép cập nhật role từ USER lên OWNER
            if (request.getRole() == Role.OWNER && profile.getRole() == Role.USER) {
                profile.setRole(Role.OWNER);
            }
            return buildAuthResponse(profileRepository.save(profile));
        }

        // 2. Check email trong DB profiles
        Profile profile = profileRepository.findByEmail(email).orElse(null);

        if (profile != null) {
            // Email ĐÃ TỒN TẠI → check user_providers xem đã link provider này chưa
            boolean alreadyLinked = userProviderRepository.existsByProfileIdAndProvider(profile.getId(), provider);
            if (!alreadyLinked) {
                // Chưa link → tự động thêm bản ghi provider mới vào user_providers
                userProviderRepository.save(UserProvider.builder()
                        .profileId(profile.getId())
                        .provider(provider)
                        .providerId(providerId)
                        .build());
            }
            // Cập nhật thông tin bổ sung từ OAuth
            profile.setEmailVerified(true);
            if (userInfo.getAvatarUrl() != null && !userInfo.getAvatarUrl().isBlank()) {
                profile.setAvatarUrl(userInfo.getAvatarUrl());
            }
            // Cho phép cập nhật role từ USER lên OWNER
            if (request.getRole() == Role.OWNER && profile.getRole() == Role.USER) {
                profile.setRole(Role.OWNER);
            }
            return buildAuthResponse(profileRepository.save(profile));
        }

        // 3. Email CHƯA TỒN TẠI → tạo profile mới + thêm vào user_providers
        Profile newProfile = Profile.builder()
                .fullName(userInfo.getFullName() != null ? userInfo.getFullName() : email)
                .email(email)
                .avatarUrl(userInfo.getAvatarUrl())
                .role(request.getRole() != null ? request.getRole() : Role.USER)
                .authProvider(provider)
                .providerId(providerId)
                .isVerified(true)
                .emailVerified(true)
                .build();
        Profile savedProfile = profileRepository.save(newProfile);

        // Thêm bản ghi vào user_providers
        userProviderRepository.save(UserProvider.builder()
                .profileId(savedProfile.getId())
                .provider(provider)
                .providerId(providerId)
                .build());

        return buildAuthResponse(savedProfile);
    }

    private AuthResponse buildAuthResponse(Profile profile) {
        return AuthResponse.builder()
                .token(jwtService.generateToken(profile))
                .tokenType("Bearer")
                .expiresInDays(JWT_EXPIRES_IN_DAYS)
                .profile(profile)
                .build();
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private String generateSixDigitCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private String generateTemporaryPassword() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            password.append(alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length())));
        }
        return password.toString();
    }

    @Override
    public void resendOtp(ResendOtpRequest request) {
        String email = normalizeEmail(request.getEmail());
        Profile profile = profileRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("Email không hợp lệ."));
        
        if (Boolean.TRUE.equals(profile.getEmailVerified())) {
            throw new BadRequestException("Tài khoản này đã được xác thực.");
        }
        
        String newCode = otpService.resendOtp(email);
        emailService.sendEmailVerificationCode(email, newCode);
    }

    @Override
    @Transactional
    public void debugCleanup() {
        userProviderRepository.deleteAll();
        
        List<Profile> all = profileRepository.findAll();
        for (Profile p : all) {
            System.out.println("DEBUG PROFILE: " + p.getEmail());
            if (p.getEmail() != null && p.getEmail().contains("0040")) {
                profileRepository.delete(p);
                System.out.println("DELETED: " + p.getEmail());
            }
        }
    }
}
