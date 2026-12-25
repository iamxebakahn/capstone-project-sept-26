package controllers;

import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;

import static org.mockito.Mockito.when;

// The catalog checks tokens with a JwtDecoder (public key from the auth service).
// In controller tests we mock that decoder: it accepts these fixed strings and returns the claims the
// auth service would put in a real token. The real SecurityConfig rules and role mapping still run.
final class TestTokens {
    static final String USER = "user-token";
    static final String ADMIN = "admin-token";
    static final String BAD = "bad-token";

    private TestTokens() {
    }

    static void teach(JwtDecoder jwtDecoder) {
        when(jwtDecoder.decode(USER)).thenReturn(jwt(USER, "USER"));
        when(jwtDecoder.decode(ADMIN)).thenReturn(jwt(ADMIN, "ADMIN"));
        when(jwtDecoder.decode(BAD)).thenThrow(new BadJwtException("signature does not match"));
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }

    private static Jwt jwt(String tokenValue, String role) {
        Instant now = Instant.now();
        return Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .subject("1")
                .claim("role", role)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .build();
    }
}
