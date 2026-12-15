package evrent.service.impl;

import evrent.dto.*;
import evrent.dto.response.ProfileResponse;
import evrent.entity.Profile;
import evrent.entity.UserProvider;
import evrent.enums.Role;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.exception.UnauthorizedException;
import evrent.repository.ProfileRepository;
import evrent.repository.UserProviderRepository;
import evrent.security.AuthTokenIssuer;
import evrent.security.JwtService;
import evrent.security.LoginAttemptService;
import evrent.security.RefreshTokenService;
import evrent.security.SecurityUtils;
import evrent.service.AuthService;
import evrent.service.EmailService;
import evrent.service.OtpService;
import evrent.service.PendingRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String PASSWORD_RESET_PREFIX = "auth:password-reset:";
    private static final long PASSWORD_RESET_TTL_SECONDS = 900; // 15 phút

    private static final String BAD_CREDENTIALS = "Sai email/số điện thoại hoặc mật khẩu. Vui lòng kiểm tra lại.";

    private final ProfileRepository profileRepository;
    private final LoginAttemptService loginAttemptService;
    private final RefreshTokenService refreshTokenService;
    private final UserProviderRepository userProviderRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityUtils securityUtils;
    private final EmailService emailService;
    private final OtpService otpService;
    private final PendingRegistrationService pendingRegistrationService;
    private final StringRedisTemplate redisTemplate;
    private final AuthTokenIssuer authTokenIssuer;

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

        // 1b. Đăng ký luôn là USER (D3). Muốn làm chủ xe: nộp hồ sơ POST /owner-applications để admin duyệt.
        if (request.getRole() == Role.ADMIN) {
            throw new BadRequestException("Không được phép đăng ký với vai trò quản trị viên.");
        }
        Role requestedRole = Role.USER;

        // 2. Sinh OTP và tạo pending registration
        String otpCode = otpService.generateSixDigitCode();
        PendingRegistration pending = new PendingRegistration(
                request.getFullName(),
                request.getPhone(),
                email,
                passwordEncoder.encode(request.getPassword()),
                requestedRole,
                otpService.hash(email, otpCode)
        );

        // 3. Lưu vào Redis (Chặn 409 nếu email đang pending)
        pendingRegistrationService.savePending(pending);

        // 4. Gửi email
        emailService.sendEmailVerificationCode(email, otpCode);

        // 5. Trả về null token - Frontend chuyển sang màn hình nhập OTP
        return null;
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        Optional<Profile> found = profileRepository.findByEmail(normalizeEmail(request.getUsername()))
                .or(() -> profileRepository.findByPhone(request.getUsername()));
        if (found.isEmpty()) {
            // Same bcrypt cost as a real check, so response time does not reveal which accounts exist.
            passwordEncoder.matches(request.getPassword(), dummyPasswordHash());
            throw new BadRequestException(BAD_CREDENTIALS);
        }
        Profile profile = found.get();
        loginAttemptService.ensureNotLocked(profile.getId());

        if (profile.getPasswordHash() == null || !passwordEncoder.matches(request.getPassword(), profile.getPasswordHash())) {
            loginAttemptService.recordFailure(profile.getId());
            throw new BadRequestException(BAD_CREDENTIALS);
        }
        loginAttemptService.reset(profile.getId());
        if (!Boolean.TRUE.equals(profile.getEmailVerified())) {
            throw new BadRequestException("Email chưa được xác thực. Vui lòng kiểm tra hộp thư và nhập mã OTP.");
        }

        return authTokenIssuer.issue(profile);
    }

    @Override
    public AuthResponse verifyEmail(VerifyEmailRequest request) {
        String email = normalizeEmail(request.getEmail());

        // 1. Không bao giờ cấp JWT nếu email đã tồn tại và đã xác thực trước đó
        Profile existingProfile = profileRepository.findByEmail(email).orElse(null);
        if (existingProfile != null && Boolean.TRUE.equals(existingProfile.getEmailVerified())) {
            throw new BadRequestException("Tài khoản này đã được xác thực email. Vui lòng đăng nhập.");
        }

        // 2. Đọc thông tin đăng ký pending từ Redis
        PendingRegistration pending = pendingRegistrationService.findPending(email)
                .orElseThrow(() -> new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại."));

        // 3. Xác thực OTP (ném lỗi nếu sai/hết hạn/quá số lần)
        otpService.verifyOtp(email, request.getCode());

        // 4. OTP đúng -> Tạo Profile trong DB lần đầu tiên (defense-in-depth: không bao giờ tạo ADMIN qua luồng đăng ký)
        Role safeRole = Role.USER; // OWNER chỉ có qua duyệt hồ sơ
        Profile profile = Profile.builder()
                .fullName(pending.getFullName())
                .phone(pending.getPhone())
                .email(pending.getEmail())
                .passwordHash(pending.getPasswordHash())
                .role(safeRole)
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
        return authTokenIssuer.issue(saved);
    }


    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (email == null || email.isBlank()) {
            return;
        }
        profileRepository.findByEmail(email).ifPresent(profile -> {
            byte[] randomBytes = new byte[32];
            SECURE_RANDOM.nextBytes(randomBytes);
            String resetToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
            String tokenHash = sha256Hex(resetToken);

            redisTemplate.opsForValue().set(
                    PASSWORD_RESET_PREFIX + tokenHash,
                    profile.getId().toString(),
                    PASSWORD_RESET_TTL_SECONDS,
                    TimeUnit.SECONDS
            );
            emailService.sendPasswordResetToken(profile.getEmail(), resetToken);
        });
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        String rawToken = request.getToken() != null ? request.getToken().trim() : "";
        if (rawToken.isEmpty()) {
            throw new BadRequestException("Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
        }
        String key = PASSWORD_RESET_PREFIX + sha256Hex(rawToken);
        String profileIdStr = redisTemplate.opsForValue().getAndDelete(key);
        if (profileIdStr == null || profileIdStr.isBlank()) {
            throw new BadRequestException("Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
        }

        Profile profile = profileRepository.findById(UUID.fromString(profileIdStr))
                .orElseThrow(() -> new BadRequestException("Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn."));

        profile.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        refreshTokenService.revokeAllSessions(profile);
        loginAttemptService.reset(profile.getId());
        profile.setAuthProvider(profile.getAuthProvider() == null ? "LOCAL" : profile.getAuthProvider());
        profileRepository.save(profile);
    }

    @Override
    public AuthResponse changePassword(ChangePasswordRequest request) {
        Profile profile = profileRepository.findById(securityUtils.currentProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));

        if (profile.getPasswordHash() == null || !passwordEncoder.matches(request.getCurrentPassword(), profile.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu hiện tại không đúng. Vui lòng kiểm tra lại.");
        }
        if (passwordEncoder.matches(request.getNewPassword(), profile.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu mới không được trùng với mật khẩu hiện tại.");
        }

        profile.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        refreshTokenService.revokeAllSessions(profile);
        profile.setAuthProvider(profile.getAuthProvider() == null ? "LOCAL" : profile.getAuthProvider());
        profileRepository.save(profile);
        // Every other session is now revoked; hand this client fresh tokens so it stays signed in.
        return authTokenIssuer.issue(profile);
    }

    /** Hash of a random secret with the live encoder settings; only used to equalize login timing. */
    private volatile String dummyPasswordHash;

    private String dummyPasswordHash() {
        String hash = dummyPasswordHash;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            dummyPasswordHash = hash;
        }
        return hash;
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot hash reset token", ex);
        }
    }

    @Override
    // On token reuse the family revocation must commit even though we answer 401.
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(String refreshToken) {
        RefreshTokenService.Issued issued = refreshTokenService.rotate(refreshToken);
        Profile profile = issued.profile();
        return AuthResponse.builder()
                .token(jwtService.generateToken(profile))
                .tokenType("Bearer")
                .expiresIn(jwtService.accessTokenTtl().toSeconds())
                .expiresInDays(refreshTokenService.refreshTokenTtl().toDays())
                .refreshToken(issued.token())
                .profile(ProfileResponse.from(profile))
                .build();
    }

    @Override
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    @Override
    public void resendOtp(ResendOtpRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (email == null || !pendingRegistrationService.isPending(email)) {
            return;
        }
        String newCode = otpService.resendOtp(email);
        emailService.sendEmailVerificationCode(email, newCode);
    }
}
