package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class JwtServiceTests {
    private static final String SECRET = "test-secret-key-that-is-at-least-32-bytes-long";
    private static final String OTHER_SECRET = "another-secret-key-that-is-also-32-bytes-or-more";

    private final JwtService jwtService = new JwtService(SECRET, 900);

    private User zeba() {
        User user = new User();
        user.setEmail("zeba@x.com");
        user.setRole(Role.USER);
        user.setPasswordHash("secret-hash");
        return user;
    }

    // ---------- happy path ----------

    @Test
    void generateToken_normalUser_carriesEmailRoleIssuerAndExpiryAndNothingElse() {
        String token = jwtService.generateToken(zeba());

        Claims claims = jwtService.parseToken(token);

        assertThat(claims.getSubject()).isEqualTo("zeba@x.com");
        assertThat(claims.get("role", String.class)).isEqualTo("USER");
        assertThat(claims.getIssuer()).isEqualTo("userAuthService");
        long lifetimeMillis = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(lifetimeMillis).isBetween(899_000L, 901_000L);
        // exactly these claims: no password hash, no password, nothing sneaked in
        assertThat(claims.keySet()).containsExactlyInAnyOrder("sub", "role", "iss", "iat", "exp");
    }

    // ---------- bad tokens ----------

    @Test
    void parseToken_payloadSwappedForAnAdminOne_isRejected() {
        String[] parts = jwtService.generateToken(zeba()).split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"hacker@x.com\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.parseToken(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_tokenSignedWithADifferentSecret_isRejected() {
        String foreignToken = new JwtService(OTHER_SECRET, 900).generateToken(zeba());

        assertThatThrownBy(() -> jwtService.parseToken(foreignToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_expiredToken_throwsExpiredJwtException() {
        // expiry is in the past: -60 seconds, so no sleeping and no risk of a same-second tie
        JwtService alreadyExpired = new JwtService(SECRET, -60);
        String token = alreadyExpired.generateToken(zeba());

        assertThatThrownBy(() -> jwtService.parseToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void parseToken_garbageText_throwsAJwtException() {
        assertThatThrownBy(() -> jwtService.parseToken("not-a-jwt"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_emptyString_throwsAJwtExceptionNotSomethingElse() {
        // the filter and the controller only catch JwtException, so anything else would become a 500
        assertThatThrownBy(() -> jwtService.parseToken(""))
                .isInstanceOf(JwtException.class);
    }

    // ---------- configuration ----------

    @Test
    void constructor_secretShorterThan32Bytes_failsFast() {
        assertThatThrownBy(() -> new JwtService("too-short", 900))
                .isInstanceOf(WeakKeyException.class);
    }
}
