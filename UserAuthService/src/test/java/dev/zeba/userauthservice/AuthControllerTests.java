package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.AuthService;
import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.controller.AuthController;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.security.SecurityConfig;
import dev.zeba.userauthservice.security.SocialLoginSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

@WebMvcTest(AuthController.class)
@EnableWebSecurity
@Import(SecurityConfig.class)
public class AuthControllerTests {
    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private JwtService jwtService;
    // SecurityConfig turns on Google/GitHub login; these stand in for the real OAuth setup
    @MockitoBean
    private SocialLoginSuccessHandler socialLoginSuccessHandler;
    @MockitoBean
    private ClientRegistrationRepository clientRegistrationRepository;

    private String json(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    private User savedUser() {
        User user = new User();
        user.setId(1L);
        user.setEmail("zeba@x.com");
        user.setRole(Role.USER);
        user.setPasswordHash("secret-hash");
        return user;
    }

    // ---------- signup ----------

    @Test
    void signup_newUser_returns201WithIdEmailAndRoleButNeverTheHash() throws Exception {
        when(authService.signup("zeba@x.com", "secret123")).thenReturn(savedUser());

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "secret123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("zeba@x.com"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void signup_existingEmail_returns409() throws Exception {
        when(authService.signup("zeba@x.com", "secret123")).thenReturn(null);

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "secret123")))
                .andExpect(status().isConflict());
    }

    @Test
    void signup_malformedEmail_returns400WithAFieldErrorAndNeverCallsTheService() throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("not-an-email", "secret123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());

        verify(authService, never()).signup(any(), any());
    }

    @Test
    void signup_emailWithATrailingSpace_returns400() throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com ", "secret123")))
                .andExpect(status().isBadRequest());

        verify(authService, never()).signup(any(), any());
    }

    @Test
    void signup_passwordOfSevenCharacters_returns400() throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "1234567")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());

        verify(authService, never()).signup(any(), any());
    }

    @Test
    void signup_passwordOfExactlyEightCharacters_isAccepted() throws Exception {
        when(authService.signup("zeba@x.com", "12345678")).thenReturn(savedUser());

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "12345678")))
                .andExpect(status().isCreated());
    }

    // ---------- login ----------

    @Test
    void login_correctCredentials_returns200WithTheToken() throws Exception {
        when(authService.login("zeba@x.com", "secret123")).thenReturn("jwt-token");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token"));
    }

    @Test
    void login_wrongCredentials_returns401() throws Exception {
        when(authService.login("zeba@x.com", "wrong-pass")).thenReturn(null);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "wrong-pass")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_shortPassword_isNotValidated_soItReachesTheServiceAndFailsAs401() throws Exception {
        when(authService.login("zeba@x.com", "abc")).thenReturn(null);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("zeba@x.com", "abc")))
                .andExpect(status().isUnauthorized());

        verify(authService).login("zeba@x.com", "abc");
    }
}
