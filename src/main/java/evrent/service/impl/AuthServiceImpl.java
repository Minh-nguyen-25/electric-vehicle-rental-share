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
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String OAUTH_LINK_PREFIX = "oauth:link:pending:";
    private static final String OAUTH_LINK_COOLDOWN_PREFIX = "oauth:link:cooldown:";
    private static final String OAUTH_LINK_ATTEMPTS_PREFIX = "oauth:link:attempts:";
    private static final String PASSWORD_RESET_PREFIX = "auth:password-reset:";
    private static final long OAUTH_LINK_TTL_SECONDS = 300; // 5 phút
    private static final long OAUTH_LINK_COOLDOWN_SECONDS = 60;
    private static final long PASSWORD_RESET_TTL_SECONDS = 900; // 15 phút
    private static final int OAUTH_LINK_MAX_ATTEMPTS = 5;

    private static final String BAD_CREDENTIALS = "Sai email/số điện thoại hoặc mật khẩu. Vui lòng kiểm tra lại.";

    private final ProfileRepository profileRepository;
    private final evrent.security.LoginAttemptService loginAttemptService;
    private final evrent.security.RefreshTokenService refreshTokenService;
    private final UserProviderRepository userProviderRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityUtils securityUtils;
    private final EmailService emailService;
    private final OAuthProviderService oAuthProviderService;
    private final OtpService otpService;
    private final PendingRegistrationService pendingRegistrationService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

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

        // 1b. Chỉ cho phép đăng ký vai trò USER hoặc OWNER (cấm đăng ký ADMIN)
        Role requestedRole = request.getRole() != null ? request.getRole() : Role.USER;
        if (requestedRole == Role.ADMIN) {
            throw new BadRequestException("Không được phép đăng ký với vai trò quản trị viên.");
        }

        // 2. Sinh OTP và tạo pending registration
        String otpCode = ((OtpServiceImpl) otpService).generateSixDigitCode();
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
        java.util.Optional<Profile> found = profileRepository.findByEmail(normalizeEmail(request.getUsername()))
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

        return buildAuthResponse(profile);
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
        Role safeRole = (pending.getRole() == Role.OWNER) ? Role.OWNER : Role.USER;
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
        return buildAuthResponse(saved);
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
        return buildAuthResponse(profile);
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
        String providerId = userInfo.getProviderId();
        String email = normalizeEmail(userInfo.getEmail());

        // ── LUỒNG ĐĂNG NHẬP OAUTH ──────────────────────────────────
        // 1. Kiểm tra xem provider + providerId đã được liên kết trước đó chưa
        UserProvider existingLink = (providerId != null && !providerId.isBlank())
                ? userProviderRepository.findByProviderAndProviderId(provider, providerId).orElse(null)
                : null;

        if (existingLink != null) {
            // Đã liên kết trước đó → Đăng nhập thành công ngay lập tức (kể cả khi lần này FB không trả về email)
            Profile profile = profileRepository.findById(existingLink.getProfileId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));
            if (userInfo.getAvatarUrl() != null && !userInfo.getAvatarUrl().isBlank() && (profile.getAvatarUrl() == null || profile.getAvatarUrl().isBlank())) {
                profile.setAvatarUrl(userInfo.getAvatarUrl());
                profile = profileRepository.save(profile);
            }
            return buildAuthResponse(profile);
        }

        // 2. Nếu chưa liên kết và Provider KHÔNG trả về email (ví dụ: Facebook không có email):
        // Tuyệt đối KHÔNG tạo email giả lập @facebook.local! Yêu cầu người dùng bổ sung email thật:
        if (email == null || email.isBlank()) {
            String pendingKey = "oauth:pending_missing_email:" + provider + ":" + providerId;
            PendingOAuthLink pendingInfo = PendingOAuthLink.builder()
                    .provider(provider)
                    .providerId(providerId)
                    .fullName(userInfo.getFullName())
                    .avatarUrl(userInfo.getAvatarUrl())
                    .build();
            try {
                redisTemplate.opsForValue().set(pendingKey, objectMapper.writeValueAsString(pendingInfo), 600, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new RuntimeException("Lỗi lưu trữ phiên đăng nhập OAuth.", e);
            }

            return AuthResponse.builder()
                    .requireEmailInput(true)
                    .provider(provider)
                    .providerId(providerId)
                    .message("Tài khoản " + provider + " của bạn chưa cung cấp email. Vui lòng nhập địa chỉ email của bạn để nhận thông báo và tiếp tục.")
                    .build();
        }

        // 3. Kiểm tra xem email này đã tồn tại trong DB profiles chưa
        Profile existingProfile = profileRepository.findByEmail(email).orElse(null);

        if (existingProfile != null) {
            // BẢO VỆ TUYỆT ĐỐI TÀI KHOẢN ADMIN: Chặn tự động liên kết qua OAuth
            if (existingProfile.getRole() == Role.ADMIN) {
                throw new BadRequestException("Tài khoản Quản trị viên (Admin) không được phép liên kết tự động qua mạng xã hội vì lý do an toàn bảo mật.");
            }

            // TRƯỜNG HỢP GOOGLE CÓ EMAIL ĐÃ XÁC THỰC:
            // Google đảm bảo email_verified == true -> Cho phép auto-link an toàn và tiện lợi
            if ("GOOGLE".equals(provider) && Boolean.TRUE.equals(userInfo.getEmailVerified())) {
                boolean alreadyLinked = userProviderRepository.existsByProfileIdAndProvider(existingProfile.getId(), provider);
                if (!alreadyLinked) {
                    userProviderRepository.save(UserProvider.builder()
                            .profileId(existingProfile.getId())
                            .provider(provider)
                            .providerId(providerId)
                            .build());
                }
                existingProfile.setEmailVerified(true);
                if (userInfo.getAvatarUrl() != null && !userInfo.getAvatarUrl().isBlank() && (existingProfile.getAvatarUrl() == null || existingProfile.getAvatarUrl().isBlank())) {
                    existingProfile.setAvatarUrl(userInfo.getAvatarUrl());
                }
                return buildAuthResponse(profileRepository.save(existingProfile));
            }

            // TRƯỜNG HỢP FACEBOOK HOẶC UNVERIFIED EMAIL:
            // TUYỆT ĐỐI KHÔNG AUTO-LINK! Kích hoạt quy trình gửi OTP về email thật để xác thực quyền sở hữu
            return initiateOAuthLinkOtp(existingProfile, provider, providerId, userInfo);
        }

        // 4. Email CHƯA TỒN TẠI → Đăng ký tài khoản mới qua OAuth
        Profile newProfile = Profile.builder()
                .fullName(userInfo.getFullName() != null && !userInfo.getFullName().isBlank() ? userInfo.getFullName() : email)
                .email(email)
                .avatarUrl(userInfo.getAvatarUrl())
                .role(Role.USER) // Luôn gán USER mặc định cho tài khoản đăng ký OAuth
                .authProvider(provider)
                .providerId(providerId)
                .isVerified(false)
                .emailVerified(Boolean.TRUE.equals(userInfo.getEmailVerified()))
                .build();
        Profile savedProfile = profileRepository.save(newProfile);

        userProviderRepository.save(UserProvider.builder()
                .profileId(savedProfile.getId())
                .provider(provider)
                .providerId(providerId)
                .build());

        return buildAuthResponse(savedProfile);
    }

    @Override
    public AuthResponse submitOAuthEmail(SubmitOAuthEmailRequest request) {
        String provider = request.getProvider().trim().toUpperCase(Locale.ROOT);
        String providerId = request.getProviderId().trim();
        String email = normalizeEmail(request.getEmail());

        String pendingKey = "oauth:pending_missing_email:" + provider + ":" + providerId;
        String raw = redisTemplate.opsForValue().get(pendingKey);
        if (raw == null) {
            throw new BadRequestException("Phiên đăng nhập " + provider + " đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại.");
        }

        PendingOAuthLink oauthInfo;
        try {
            oauthInfo = objectMapper.readValue(raw, PendingOAuthLink.class);
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích phiên đăng nhập.");
        }

        Profile existingProfile = profileRepository.findByEmail(email).orElse(null);

        if (existingProfile != null) {
            if (existingProfile.getRole() == Role.ADMIN) {
                throw new BadRequestException("Tài khoản Quản trị viên (Admin) không được phép liên kết qua mạng xã hội vì lý do an toàn bảo mật.");
            }

            // Email đã tồn tại trong DB -> Gửi OTP để xác thực và liên kết
            return initiateOAuthLinkOtp(existingProfile, provider, providerId, OAuthUserInfo.builder()
                    .providerId(providerId)
                    .email(email)
                    .fullName(oauthInfo.getFullName())
                    .avatarUrl(oauthInfo.getAvatarUrl())
                    .build());
        }

        // Email chưa tồn tại -> Tạo phiên chờ đăng ký tài khoản mới với email này sau khi nhập đúng OTP
        String otpCode = generateSixDigitCode();
        PendingOAuthLink pendingNewUser = PendingOAuthLink.builder()
                .email(email)
                .provider(provider)
                .providerId(providerId)
                .fullName(oauthInfo.getFullName())
                .avatarUrl(oauthInfo.getAvatarUrl())
                .otpHash(otpService.hash(email, otpCode))
                .isNewProfile(true)
                .build();

        try {
            String json = objectMapper.writeValueAsString(pendingNewUser);
            redisTemplate.opsForValue().set(OAUTH_LINK_PREFIX + email, json, OAUTH_LINK_TTL_SECONDS, TimeUnit.SECONDS);
            redisTemplate.delete(OAUTH_LINK_ATTEMPTS_PREFIX + email);
            redisTemplate.opsForValue().set(OAUTH_LINK_COOLDOWN_PREFIX + email, "1", OAUTH_LINK_COOLDOWN_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException("Lỗi lưu trữ phiên xác thực email.", e);
        }

        emailService.sendEmailVerificationCode(email, otpCode);

        return AuthResponse.builder()
                .requireLinkingVerification(true)
                .pendingEmail(email)
                .provider(provider)
                .providerId(providerId)
                .message("Mã OTP xác nhận đã được gửi về email " + email + ". Vui lòng nhập mã để hoàn tất kích hoạt tài khoản.")
                .build();
    }

    private AuthResponse initiateOAuthLinkOtp(Profile existingProfile, String provider, String providerId, OAuthUserInfo userInfo) {
        String email = existingProfile.getEmail();
        String otpCode = generateSixDigitCode();

        PendingOAuthLink pendingLink = PendingOAuthLink.builder()
                .profileId(existingProfile.getId())
                .email(email)
                .provider(provider)
                .providerId(providerId)
                .fullName(userInfo.getFullName())
                .avatarUrl(userInfo.getAvatarUrl())
                .otpHash(otpService.hash(email, otpCode))
                .isNewProfile(false)
                .build();

        try {
            String json = objectMapper.writeValueAsString(pendingLink);
            redisTemplate.opsForValue().set(OAUTH_LINK_PREFIX + email, json, OAUTH_LINK_TTL_SECONDS, TimeUnit.SECONDS);
            redisTemplate.delete(OAUTH_LINK_ATTEMPTS_PREFIX + email);
            redisTemplate.opsForValue().set(OAUTH_LINK_COOLDOWN_PREFIX + email, "1", OAUTH_LINK_COOLDOWN_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException("Lỗi lưu trữ phiên xác thực liên kết.", e);
        }

        emailService.sendEmailVerificationCode(email, otpCode);

        return AuthResponse.builder()
                .requireLinkingVerification(true)
                .pendingEmail(email)
                .provider(provider)
                .providerId(providerId)
                .message("Email này đã được đăng ký trên hệ thống. Để bảo mật, mã OTP xác nhận đã được gửi về email của bạn để hoàn tất liên kết tài khoản " + provider + ".")
                .build();
    }

    @Override
    public AuthResponse confirmOAuthLink(ConfirmOAuthLinkRequest request) {
        String email = normalizeEmail(request.getEmail());
        String key = OAUTH_LINK_PREFIX + email;
        String attemptsKey = OAUTH_LINK_ATTEMPTS_PREFIX + email;

        long attempt = otpService.consumeVerificationAttempt(
                attemptsKey,
                key,
                OAUTH_LINK_TTL_SECONDS,
                OAUTH_LINK_MAX_ATTEMPTS
        );
        if (attempt == -2L) {
            throw new BadRequestException("Phiên xác thực liên kết tài khoản đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại.");
        }
        if (attempt == -1L) {
            throw new BadRequestException("Bạn đã nhập sai OTP quá " + OAUTH_LINK_MAX_ATTEMPTS + " lần. Phiên xác thực đã bị hủy, vui lòng đăng nhập lại.");
        }

        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null) {
            throw new BadRequestException("Phiên xác thực liên kết tài khoản đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại.");
        }

        PendingOAuthLink pending;
        try {
            pending = objectMapper.readValue(raw, PendingOAuthLink.class);
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích dữ liệu phiên xác thực. Vui lòng thử lại.");
        }

        String submittedCode = request.getCode() != null ? request.getCode().trim() : "";
        if (!otpService.matches(pending.getEmail(), submittedCode, pending.getOtpHash())) {
            if (attempt >= OAUTH_LINK_MAX_ATTEMPTS) {
                redisTemplate.delete(key);
                redisTemplate.delete(attemptsKey);
                throw new BadRequestException("Bạn đã nhập sai OTP quá " + OAUTH_LINK_MAX_ATTEMPTS + " lần. Phiên xác thực đã bị hủy, vui lòng đăng nhập lại.");
            }
            long remaining = OAUTH_LINK_MAX_ATTEMPTS - attempt;
            throw new BadRequestException("Mã OTP không chính xác. Bạn còn " + remaining + " lần thử.");
        }

        Profile profile;
        if (Boolean.TRUE.equals(pending.getIsNewProfile())) {
            // TẠO PROFILE MỚI VỚI EMAIL THẬT ĐÃ ĐƯỢC XÁC THỰC OTP
            Profile newProfile = Profile.builder()
                    .fullName(pending.getFullName() != null && !pending.getFullName().isBlank() ? pending.getFullName() : email)
                    .email(email)
                    .avatarUrl(pending.getAvatarUrl())
                    .role(Role.USER)
                    .authProvider(pending.getProvider())
                    .providerId(pending.getProviderId())
                    .isVerified(false)
                    .emailVerified(true)
                    .build();
            profile = profileRepository.save(newProfile);
        } else {
            // LIÊN KẾT PROFILE ĐÃ TỒN TẠI
            profile = profileRepository.findById(pending.getProfileId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));
            if (pending.getAvatarUrl() != null && !pending.getAvatarUrl().isBlank() && (profile.getAvatarUrl() == null || profile.getAvatarUrl().isBlank())) {
                profile.setAvatarUrl(pending.getAvatarUrl());
                profile = profileRepository.save(profile);
            }
        }

        boolean alreadyLinked = userProviderRepository.existsByProfileIdAndProvider(profile.getId(), pending.getProvider());
        if (!alreadyLinked) {
            userProviderRepository.save(UserProvider.builder()
                    .profileId(profile.getId())
                    .provider(pending.getProvider())
                    .providerId(pending.getProviderId())
                    .build());
        }

        // Xóa key Redis sau khi xác thực thành công
        redisTemplate.delete(key);
        redisTemplate.delete(attemptsKey);
        redisTemplate.delete(OAUTH_LINK_COOLDOWN_PREFIX + email);
        if (pending.getProviderId() != null) {
            redisTemplate.delete("oauth:pending_missing_email:" + pending.getProvider() + ":" + pending.getProviderId());
        }

        return buildAuthResponse(profile);
    }

    @Override
    public void resendOAuthLinkOtp(String email) {
        String normalizedEmail = normalizeEmail(email);
        String cooldownKey = OAUTH_LINK_COOLDOWN_PREFIX + normalizedEmail;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            Long expire = redisTemplate.getExpire(cooldownKey, TimeUnit.SECONDS);
            throw new BadRequestException("Vui lòng đợi " + (expire != null ? expire : OAUTH_LINK_COOLDOWN_SECONDS) + " giây để yêu cầu mã mới.");
        }

        String key = OAUTH_LINK_PREFIX + normalizedEmail;
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null) {
            throw new BadRequestException("Phiên xác thực liên kết đã hết hạn. Vui lòng thực hiện đăng nhập lại.");
        }

        try {
            PendingOAuthLink pending = objectMapper.readValue(raw, PendingOAuthLink.class);
            String newOtp = generateSixDigitCode();
            pending.setOtpHash(otpService.hash(normalizedEmail, newOtp));
            String json = objectMapper.writeValueAsString(pending);
            Long remainingTtl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            long ttl = (remainingTtl != null && remainingTtl > 0) ? remainingTtl : OAUTH_LINK_TTL_SECONDS;
            redisTemplate.opsForValue().set(key, json, ttl, TimeUnit.SECONDS);
            redisTemplate.opsForValue().set(cooldownKey, "1", OAUTH_LINK_COOLDOWN_SECONDS, TimeUnit.SECONDS);

            emailService.sendEmailVerificationCode(normalizedEmail, newOtp);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception e) {
            throw new RuntimeException("Lỗi gửi lại mã OTP.", e);
        }
    }

    private AuthResponse buildAuthResponse(Profile profile) {
        return AuthResponse.builder()
                .token(jwtService.generateToken(profile))
                .refreshToken(refreshTokenService.issue(profile))
                .expiresIn(jwtService.accessTokenTtl().toSeconds())
                .tokenType("Bearer")
                .expiresInDays(refreshTokenService.refreshTokenTtl().toDays())
                .profile(evrent.dto.response.ProfileResponse.from(profile))
                .build();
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

    private String generateSixDigitCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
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
    @Transactional(noRollbackFor = evrent.exception.UnauthorizedException.class)
    public AuthResponse refresh(String refreshToken) {
        evrent.security.RefreshTokenService.Issued issued = refreshTokenService.rotate(refreshToken);
        Profile profile = issued.profile();
        return AuthResponse.builder()
                .token(jwtService.generateToken(profile))
                .tokenType("Bearer")
                .expiresIn(jwtService.accessTokenTtl().toSeconds())
                .expiresInDays(refreshTokenService.refreshTokenTtl().toDays())
                .refreshToken(issued.token())
                .profile(evrent.dto.response.ProfileResponse.from(profile))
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
