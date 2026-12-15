package evrent.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import evrent.entity.Profile;
import evrent.enums.Role;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P4-3: only well-formed, correctly signed, unexpired access tokens of the current version are accepted. */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-with-at-least-32-bytes-0123456789";
    private final JwtService jwt = new JwtService(SECRET, 30);

    private Profile profile(int version) {
        return Profile.builder().id(UUID.randomUUID()).role(Role.USER).tokenVersion(version).build();
    }

    private String sign(JWTClaimsSet claims, String secret) throws Exception {
        SignedJWT t = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        t.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return t.serialize();
    }

    private JWTClaimsSet.Builder valid(UUID sub) {
        return new JWTClaimsSet.Builder().issuer("evrent").audience("evrent-api").subject(sub.toString())
                .expirationTime(Date.from(Instant.now().plusSeconds(600))).claim("typ", "access").claim("ver", 0);
    }

    @Test
    void roundTripAndVersionCheck() {
        Profile p = profile(3);
        JwtService.AccessToken t = jwt.parseAccessToken(jwt.generateToken(p)).orElseThrow();
        assertEquals(p.getId(), t.profileId());
        assertTrue(t.isCurrentFor(p));
        p.setTokenVersion(4);
        assertTrue(!t.isCurrentFor(p), "bumping the version revokes the token");
    }

    @Test
    void rejectsAlgNoneTamperingAndForeignKey() throws Exception {
        UUID id = UUID.randomUUID();
        String none = new PlainJWT(new PlainHeader(), valid(id).build()).serialize();
        assertTrue(jwt.parseAccessToken(none).isEmpty(), "alg=none");

        String good = sign(valid(id).build(), SECRET);
        String[] parts = good.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                valid(UUID.randomUUID()).build().toString().getBytes(StandardCharsets.UTF_8));
        assertTrue(jwt.parseAccessToken(parts[0] + "." + forgedPayload + "." + parts[2]).isEmpty(), "tampered payload");

        assertTrue(jwt.parseAccessToken(sign(valid(id).build(), SECRET.replace('0', 'x'))).isEmpty(), "other key");
        assertTrue(jwt.parseAccessToken(good).isPresent());
    }

    @Test
    void rejectsWrongIssuerAudienceTypeExpiryOrMissingVersion() throws Exception {
        UUID id = UUID.randomUUID();
        assertTrue(jwt.parseAccessToken(sign(valid(id).issuer("someone").build(), SECRET)).isEmpty());
        assertTrue(jwt.parseAccessToken(sign(valid(id).audience("other").build(), SECRET)).isEmpty());
        assertTrue(jwt.parseAccessToken(sign(valid(id).claim("typ", "refresh").build(), SECRET)).isEmpty());
        assertTrue(jwt.parseAccessToken(sign(valid(id).expirationTime(Date.from(Instant.now().minusSeconds(120))).build(), SECRET)).isEmpty());
        assertTrue(jwt.parseAccessToken(sign(valid(id).claim("ver", null).build(), SECRET)).isEmpty());
        assertTrue(jwt.parseAccessToken("garbage").isEmpty());
    }

    @Test
    void refusesShortSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 30));
    }
}
