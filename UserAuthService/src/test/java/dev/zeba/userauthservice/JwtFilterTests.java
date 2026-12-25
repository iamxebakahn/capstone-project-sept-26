package dev.zeba.userauthservice;
import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.security.JwtFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public class JwtFilterTests {
    private final JwtService jwtService = new JwtService(900, "shopnest-api");
    private final JwtFilter filter = new JwtFilter(jwtService);

    // SecurityContextHolder is shared static state, so every test must start and end clean
    @BeforeEach
    void clearBefore() {
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clearAfter() {
        SecurityContextHolder.clearContext();
    }

    private User userWithRole(Role role) {
        User user = new User();
        user.setId(7L);
        user.setEmail("zeba@x.com");
        user.setRole(role);
        return user;
    }

    // runs the filter and checks the one thing that must ALWAYS hold: the request is passed on
    private MockHttpServletResponse run(String authorizationHeader) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorizationHeader != null) {
            request.addHeader("Authorization", authorizationHeader);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        return response;
    }

    private MockHttpServletRequest requestWith(String authorizationHeader) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", authorizationHeader);
        return request;
    }

    private Authentication currentAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    // ---------- header shapes that are ignored ----------

    @Test
    void noAuthorizationHeader_leavesTheContextEmptyAndNeverRejectsItself() throws Exception {
        MockHttpServletResponse response = run(null);

        assertThat(currentAuthentication()).isNull();
        assertThat(response.getStatus()).isEqualTo(200); // the filter never answers 401, the security rules do
    }

    @ParameterizedTest
    @ValueSource(strings = {"Token abc", "bearer abc", "Bearerabc", "Basic abc"})
    void wrongPrefix_isIgnoredLikeNoHeader(String header) throws Exception {
        run(header);

        assertThat(currentAuthentication()).isNull();
    }

    // ---------- good tokens ----------

    @Test
    void validUserToken_authenticatesWithTheUserIdAndExactlyRoleUser() throws Exception {
        run("Bearer " + jwtService.generateToken(userWithRole(Role.USER)));

        Authentication auth = currentAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("7");   // subject is the user id
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER");
    }

    @Test
    void validAdminToken_authenticatesWithExactlyRoleAdmin() throws Exception {
        run("Bearer " + jwtService.generateToken(userWithRole(Role.ADMIN)));

        assertThat(currentAuthentication().getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN");
    }

    // ---------- bad tokens: treated as anonymous, never as an error ----------

    @Test
    void tamperedToken_leavesTheContextEmpty() throws Exception {
        String[] parts = jwtService.generateToken(userWithRole(Role.USER)).split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"1\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));

        run("Bearer " + parts[0] + "." + forgedPayload + "." + parts[2]);

        assertThat(currentAuthentication()).isNull();
    }

    @Test
    void expiredToken_leavesTheContextEmpty() throws Exception {
        // the filter must use the SAME JwtService (same key) so the token fails on expiry, not on signature
        JwtService expiringService = new JwtService(-60, "shopnest-api");
        String expired = expiringService.generateToken(userWithRole(Role.USER));

        new JwtFilter(expiringService).doFilter(requestWith("Bearer " + expired), new MockHttpServletResponse(), mock(FilterChain.class));

        assertThat(currentAuthentication()).isNull();
    }

    @Test
    void garbageToken_leavesTheContextEmpty() throws Exception {
        run("Bearer not-a-jwt");

        assertThat(currentAuthentication()).isNull();
    }

    @Test
    void emptyTokenAfterBearer_leavesTheContextEmptyWithoutThrowing() throws Exception {
        run("Bearer ");

        assertThat(currentAuthentication()).isNull();
    }

    @Test
    void badToken_wipesAnAuthenticationThatWasAlreadyInTheContext() throws Exception {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("someone", "pw", "ROLE_USER"));

        run("Bearer not-a-jwt");

        assertThat(currentAuthentication()).isNull();
    }
}
