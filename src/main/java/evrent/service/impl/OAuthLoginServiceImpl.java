package evrent.service.impl;

import evrent.dto.*;
import evrent.entity.Profile;
import evrent.entity.UserProvider;
import evrent.enums.Role;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.UserProviderRepository;
import evrent.security.AuthTokenIssuer;
import evrent.service.EmailService;
import evrent.service.OAuthLoginService;
import evrent.service.OAuthProviderService;
import evrent.service.OtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Sign-in with Google/Facebook/...: direct login for a linked account, sign-up for a new one,
 * and linking to an existing email account only after an OTP sent to that email.
 * Split out of AuthServiceImpl (P7).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class OAuthLoginServiceImpl implements OAuthLoginService {

    private static final String OAUTH_LINK_PREFIX = "oauth:link:pending:";
    private static final String OAUTH_LINK_COOLDOWN_PREFIX = "oauth:link:cooldown:";
    private static final String OAUTH_LINK_ATTEMPTS_PREFIX = "oauth:link:attempts:";
    private static final long OAUTH_LINK_TTL_SECONDS = 300; // 5 phút
    private static final long OAUTH_LINK_COOLDOWN_SECONDS = 60;
    private static final int OAUTH_LINK_MAX_ATTEMPTS = 5;

    private final ProfileRepository profileRepository;
    private final UserProviderRepository userProviderRepository;
    private final OAuthProviderService oAuthProviderService;
    private final OtpService otpService;
    private final EmailService emailService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AuthTokenIssuer authTokenIssuer;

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
            return authTokenIssuer.issue(profile);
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
                throw new IllegalStateException("Lỗi lưu trữ phiên đăng nhập OAuth.", e);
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
                return authTokenIssuer.issue(profileRepository.save(existingProfile));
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

        return authTokenIssuer.issue(savedProfile);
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
        String otpCode = otpService.generateSixDigitCode();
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
            throw new IllegalStateException("Lỗi lưu trữ phiên xác thực email.", e);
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
        String otpCode = otpService.generateSixDigitCode();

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
            throw new IllegalStateException("Lỗi lưu trữ phiên xác thực liên kết.", e);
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

        return authTokenIssuer.issue(profile);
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
            String newOtp = otpService.generateSixDigitCode();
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
            throw new IllegalStateException("Lỗi gửi lại mã OTP.", e);
        }
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
