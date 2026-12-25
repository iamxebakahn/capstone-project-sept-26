package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class JwtServiceTests {
    private static final String AUDIENCE = "shopnest-api";

    // each JwtService makes its own RSA key pair, so two instances never trust each other's tokens
    private final JwtService jwtService = new JwtService(900, AUDIENCE);

    private User zeba() {
        User user = new User();
        user.setId(7L);
        user.setEmail("zeba@x.com");
        user.setRole(Role.USER);
        user.setPasswordHash("secret-hash");
        return user;
    }

    // ---------- happy path ----------

    @Test
    void generateToken_normalUser_carriesIdRoleEmailIssuerAudienceAndExpiryAndNothingElse() {
        String token = jwtService.generateToken(zeba());

        Claims claims = jwtService.parseToken(token);

        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get("role", String.class)).isEqualTo("USER");
        assertThat(claims.get("email", String.class)).isEqualTo("zeba@x.com");
        assertThat(claims.getIssuer()).isEqualTo("userauthservice");
        assertThat(claims.getAudience()).containsExactly(AUDIENCE);
        long lifetimeMillis = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(lifetimeMillis).isBetween(899_000L, 901_000L);
        // exactly these claims: no password hash, nothing sneaked in
        assertThat(claims.keySet()).containsExactlyInAnyOrder("sub", "role", "email", "iss", "aud", "iat", "exp");
    }

    @Test
    void generateToken_socialLoginUserWithoutEmail_hasNoEmailClaim() {
        User github = new User();
        github.setId(8L);
        github.setRole(Role.USER);
        github.setProvider("github");
        github.setProviderUserId("12345");

        Claims claims = jwtService.parseToken(jwtService.generateToken(github));

        assertThat(claims.getSubject()).isEqualTo("8");
        assertThat(claims.containsKey("email")).isFalse();
    }

    // ---------- bad tokens ----------

    @Test
    void parseToken_payloadSwappedForAnAdminOne_isRejected() {
        String[] parts = jwtService.generateToken(zeba()).split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"1\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.parseToken(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_tokenSignedWithADifferentKey_isRejected() {
        String foreignToken = new JwtService(900, AUDIENCE).generateToken(zeba());

        assertThatThrownBy(() -> jwtService.parseToken(foreignToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_expiredToken_throwsExpiredJwtException() {
        // expiry is in the past: -60 seconds, so no sleeping and no risk of a same-second tie.
        // Same instance on purpose: a different instance would fail on the key, not the expiry.
        JwtService alreadyExpired = new JwtService(-60, AUDIENCE);
        String token = alreadyExpired.generateToken(zeba());

        assertThatThrownBy(() -> alreadyExpired.parseToken(token))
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

    // ---------- the public key other services read ----------

    @Test
    void publicKeyAsJwk_isAnRsaSigningKeyWithTheSameIdAsTheTokenHeader() {
        Map<String, Object> jwk = jwtService.publicKeyAsJwk();
        String header = new String(Base64.getUrlDecoder().decode(
                jwtService.generateToken(zeba()).split("\\.")[0]), StandardCharsets.UTF_8);

        assertThat(jwk).containsEntry("kty", "RSA").containsEntry("alg", "RS256").containsEntry("use", "sig");
        assertThat(jwk).containsKeys("n", "e");
        assertThat(jwk).doesNotContainKeys("d", "p", "q");   // never leak the private parts
        assertThat(header).contains("\"kid\":\"" + jwk.get("kid") + "\"");
    }
}
