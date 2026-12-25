package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.AuthService;
import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.controller.AuthController;
import dev.zeba.userauthservice.controller.JwtKeyController;
import dev.zeba.userauthservice.controller.UserController;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.repository.UserRepository;
import dev.zeba.userauthservice.security.SecurityConfig;
import dev.zeba.userauthservice.security.SocialLoginSuccessHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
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

@WebMvcTest({AuthController.class, UserController.class, JwtKeyController.class})
@EnableWebSecurity
@Import({SecurityConfig.class, JwtService.class})
@TestPropertySource(properties = {
        "jwt.expiry-seconds=900",
        "jwt.audience=shopnest-api"})
public class AuthSecurityTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;          // the REAL one, same secret as the app would use
    @MockitoBean private AuthService authService;
    @MockitoBean private UserRepository userRepository;
    // SecurityConfig turns on Google/GitHub login; these stand in for the real OAuth setup
    @MockitoBean private SocialLoginSuccessHandler socialLoginSuccessHandler;
    @MockitoBean private ClientRegistrationRepository clientRegistrationRepository;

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
        // a token whose expiry is in the past, signed by ANOTHER key: rejected either way
        return new JwtService(-60, "shopnest-api").generateToken(user(Role.USER));
    }

    private String forgedAdminToken() {
        String[] parts = tokenFor(Role.USER).split("\\.");
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"1\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));
        return parts[0] + "." + payload + "." + parts[2];
    }

    private String tokenFromAnotherAuthServer() {
        return new JwtService(900, "shopnest-api").generateToken(user(Role.ADMIN));
    }

    // ---------- a protected URL: /user/me ----------

    @Test
    void protectedUrl_noToken_returns401AndNeverReachesTheController() throws Exception {
        mockMvc.perform(get("/user/me"))
                .andExpect(status().isUnauthorized());

        verify(userRepository, never()).findById(any());
    }

    @Test
    void protectedUrl_validToken_reachesTheControllerAndSeesTheEmail() throws Exception {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(Role.USER)));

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
    void validateToken_tokenSignedByAnotherKey_returns401() throws Exception {
        mockMvc.perform(get("/auth/validateToken")
                        .header("Authorization", "Bearer " + tokenFromAnotherAuthServer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedUrl_tokenSignedByAnotherKey_returns401() throws Exception {
        mockMvc.perform(get("/user/me").header("Authorization", "Bearer " + tokenFromAnotherAuthServer()))
                .andExpect(status().isUnauthorized());
    }

    // ---------- the public key endpoint ----------

    @Test
    void jwks_isPublicAndListsOneRsaKey() throws Exception {
        mockMvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys.length()").value(1))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"));
    }
}
