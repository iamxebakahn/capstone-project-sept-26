package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.AuthService;
import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.controller.AuthController;
import dev.zeba.userauthservice.controller.UserController;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.repository.UserRepository;
import dev.zeba.userauthservice.security.SecurityConfig;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, UserController.class})
@EnableWebSecurity
@Import({SecurityConfig.class, JwtService.class})
@TestPropertySource(properties = {
        "jwt.secret-key=" + AuthSecurityTests.SECRET,
        "jwt.expiration=900"})
public class AuthSecurityTests {
    static final String SECRET = "test-secret-key-that-is-at-least-32-bytes-long";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;          // the REAL one, same secret as the app would use
    @MockitoBean private AuthService authService;
    @MockitoBean private UserRepository userRepository;

    private User user(Role role) {
        User user = new User();
        user.setId(1L);
        user.setEmail("zeba@x.com");
        user.setRole(role);
        return user;
    }

    private String tokenFor(Role role) {
        return jwtService.generateToken(user(role));
    }

    private String expiredToken() {
        return new JwtService(SECRET, -60).generateToken(user(Role.USER));
    }

    private String forgedAdminToken() {
        String[] parts = tokenFor(Role.USER).split("\\.");
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"hacker@x.com\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));
        return parts[0] + "." + payload + "." + parts[2];
    }

    private String validlySignedTokenWithRole(String role) {
        return Jwts.builder()
                .subject("zeba@x.com")
                .claim("role", role)
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    // ---------- a protected URL: /user/me ----------

    @Test
    void protectedUrl_noToken_returns401AndNeverReachesTheController() throws Exception {
        mockMvc.perform(get("/user/me"))
                .andExpect(status().isUnauthorized());

        verify(userRepository, never()).findByEmail(any());
    }

    @Test
    void protectedUrl_validToken_reachesTheControllerAndSeesTheEmail() throws Exception {
        when(userRepository.findByEmail("zeba@x.com")).thenReturn(Optional.of(user(Role.USER)));

        mockMvc.perform(get("/user/me").header("Authorization", "Bearer " + tokenFor(Role.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("zeba@x.com"));
    }

    @Test
    void protectedUrl_forgedAdminToken_returns401() throws Exception {
        mockMvc.perform(get("/user/me").header("Authorization", "Bearer " + forgedAdminToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedUrl_expiredToken_returns401() throws Exception {
        mockMvc.perform(get("/user/me").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedUrl_emptyTokenAfterBearer_returns401NotA500() throws Exception {
        mockMvc.perform(get("/user/me").header("Authorization", "Bearer "))
                .andExpect(status().isUnauthorized());
    }

    // ---------- GET /auth/validateToken ----------

    @Test
    void validateToken_validAdminToken_returns200WithEmailAndRole() throws Exception {
        mockMvc.perform(get("/auth/validateToken").header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("zeba@x.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void validateToken_noHeaderAtAll_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validateToken_wrongPrefix_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken").header("Authorization", "Basic abc"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validateToken_forgedAdminToken_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken").header("Authorization", "Bearer " + forgedAdminToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validateToken_expiredToken_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validateToken_emptyTokenAfterBearer_returns401NotA500() throws Exception {
        mockMvc.perform(get("/auth/validateToken").header("Authorization", "Bearer "))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validateToken_validSignatureButUnknownRole_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken")
                        .header("Authorization", "Bearer " + validlySignedTokenWithRole("SUPERUSER")))
                .andExpect(status().isUnauthorized());
    }
}
