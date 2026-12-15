package evrent.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import evrent.entity.Profile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Short-lived HS256 access tokens (Nimbus JOSE). A token is accepted only if the algorithm, issuer,
 * audience, type and expiry match, and its {@code ver} claim equals the profile's current token version
 * (bumped on password change, ban or role change, which revokes every outstanding token).
 */
@Service
public class JwtService {

    static final String ISSUER = "evrent";
    static final String AUDIENCE = "evrent-api";
    static final String TOKEN_TYPE = "access";
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);

    private final byte[] secret;
    private final Duration accessTtl;
    private final MACSigner signer;
    private final MACVerifier verifier;

    /** Claims of a verified access token. */
    public record AccessToken(UUID profileId, int tokenVersion) {
        public boolean isCurrentFor(Profile profile) {
            return profile != null && profile.getId().equals(profileId)
                    && tokenVersion == Objects.requireNonNullElse(profile.getTokenVersion(), 0);
        }
    }

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.access-ttl-minutes:30}") long accessTtlMinutes) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256");
        }
        this.accessTtl = Duration.ofMinutes(accessTtlMinutes);
        try {
            this.signer = new MACSigner(this.secret);
            this.verifier = new MACVerifier(this.secret);
        } catch (JOSEException e) {
            throw new IllegalStateException("Invalid JWT secret", e);
        }
    }

    public Duration accessTokenTtl() {
        return accessTtl;
    }

    public String generateToken(Profile profile) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject(profile.getId().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(accessTtl)))
                .claim("typ", TOKEN_TYPE)
                .claim("role", profile.getRole().name())
                .claim("ver", Objects.requireNonNullElse(profile.getTokenVersion(), 0))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(), claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign JWT", e);
        }
        return jwt.serialize();
    }

    /** Verifies signature and standard claims; empty for anything not a current-format access token. */
    public Optional<AccessToken> parseAccessToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet c = jwt.getJWTClaimsSet();
            Instant now = Instant.now();
            if (!ISSUER.equals(c.getIssuer())
                    || c.getAudience() == null || !c.getAudience().equals(List.of(AUDIENCE))
                    || !TOKEN_TYPE.equals(c.getStringClaim("typ"))
                    || c.getExpirationTime() == null
                    || !now.isBefore(c.getExpirationTime().toInstant().plus(CLOCK_SKEW))
                    || c.getSubject() == null
                    || c.getIntegerClaim("ver") == null) {
                return Optional.empty();
            }
            return Optional.of(new AccessToken(UUID.fromString(c.getSubject()), c.getIntegerClaim("ver")));
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
