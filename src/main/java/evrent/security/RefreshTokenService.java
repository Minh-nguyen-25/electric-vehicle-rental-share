package evrent.security;

import evrent.entity.Profile;
import evrent.entity.RefreshToken;
import evrent.exception.UnauthorizedException;
import evrent.repository.ProfileRepository;
import evrent.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Rotating refresh tokens. Each use returns a new token and retires the old one; using a retired token
 * again means it leaked, so the whole login family is revoked.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    /** Grace period for two tabs refreshing at once with the same token. */
    private static final Duration ROTATION_GRACE = Duration.ofSeconds(10);

    private final RefreshTokenRepository repository;
    private final ProfileRepository profileRepository;

    @Value("${app.jwt.refresh-ttl-days:7}")
    private long refreshTtlDays = 7;

    public record Issued(String token, Profile profile) {}

    public Duration refreshTokenTtl() {
        return Duration.ofDays(refreshTtlDays);
    }

    /** Starts a new login family. */
    @Transactional
    public String issue(Profile profile) {
        return create(profile.getId(), UUID.randomUUID());
    }

    /** Exchanges a refresh token for a new one; the caller then mints an access token for the profile. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Issued rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw invalid();
        }
        RefreshToken current = repository.findByTokenHashForUpdate(hash(rawToken)).orElseThrow(RefreshTokenService::invalid);
        LocalDateTime now = LocalDateTime.now();

        if (current.getRevokedAt() != null || !current.getExpiresAt().isAfter(now)) {
            throw invalid();
        }
        if (current.getRotatedAt() != null && current.getRotatedAt().plus(ROTATION_GRACE).isBefore(now)) {
            log.warn("[RefreshToken] Reuse of rotated token detected for profile {}; revoking family {}",
                    current.getProfileId(), current.getFamilyId());
            repository.revokeFamily(current.getFamilyId(), now);
            throw invalid();
        }

        Profile profile = profileRepository.findById(current.getProfileId()).orElseThrow(RefreshTokenService::invalid);
        if (Boolean.TRUE.equals(profile.getBanned()) || !Boolean.TRUE.equals(profile.getEmailVerified())) {
            repository.revokeAllForProfile(profile.getId(), now);
            throw invalid();
        }
        current.setRotatedAt(now);
        repository.save(current);
        return new Issued(create(profile.getId(), current.getFamilyId()), profile);
    }

    /** Logout: revokes the family of this token. Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.findByTokenHashForUpdate(hash(rawToken))
                .ifPresent(t -> repository.revokeFamily(t.getFamilyId(), LocalDateTime.now()));
    }

    /**
     * Ends every session of a profile: bumps its token version (outstanding access tokens stop working
     * on their next request) and revokes all refresh tokens. The caller saves the profile.
     */
    @Transactional
    public void revokeAllSessions(Profile profile) {
        profile.setTokenVersion(java.util.Objects.requireNonNullElse(profile.getTokenVersion(), 0) + 1);
        revokeAll(profile.getId());
    }

    /** Revokes every refresh token of a profile. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void revokeAll(UUID profileId) {
        repository.revokeAllForProfile(profileId, LocalDateTime.now());
    }

    @Scheduled(cron = "0 17 3 * * *")
    @Transactional
    public void purgeExpired() {
        int n = repository.deleteExpiredBefore(LocalDateTime.now().minusDays(1));
        if (n > 0) {
            log.info("[RefreshToken] Purged {} expired tokens", n);
        }
    }

    private String create(UUID profileId, UUID familyId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = "evr_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime now = LocalDateTime.now();
        repository.save(RefreshToken.builder()
                .id(UUID.randomUUID())
                .profileId(profileId)
                .familyId(familyId)
                .tokenHash(hash(raw))
                .createdAt(now)
                .expiresAt(now.plusDays(refreshTtlDays))
                .build());
        return raw;
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
    }
}
