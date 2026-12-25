//package security;
//
//import dev.zeba.productcatalogservice.clients.AuthClient;
//import dev.zeba.productcatalogservice.dto.AuthUserDto;
//import dev.zeba.productcatalogservice.security.TokenValidationFilter;
//import jakarta.servlet.FilterChain;
//import org.junit.jupiter.api.Test;
//import org.junit.jupiter.params.ParameterizedTest;
//import org.junit.jupiter.params.provider.ValueSource;
//import org.springframework.http.HttpStatus;
//import org.springframework.mock.web.MockHttpServletRequest;
//import org.springframework.mock.web.MockHttpServletResponse;
//import org.springframework.web.client.HttpClientErrorException;
//import org.springframework.web.client.HttpServerErrorException;
//import org.springframework.web.client.ResourceAccessException;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.Mockito.*;
//
//public class TokenValidationFilterTests {
//    private final AuthClient authClient = mock(AuthClient.class);
//    private final FilterChain chain = mock(FilterChain.class);
//    private final TokenValidationFilter filter = new TokenValidationFilter(authClient);
//
//    private AuthUserDto user(String role) {
//        AuthUserDto dto = new AuthUserDto();
//        dto.setEmail("zeba@x.com");
//        dto.setRole(role);
//        return dto;
//    }
//
//    private MockHttpServletResponse run(String method, String header) throws Exception {
//        MockHttpServletRequest request = new MockHttpServletRequest(method, "/products");
//        if (header != null) {
//            request.addHeader("Authorization", header);
//        }
//        MockHttpServletResponse response = new MockHttpServletResponse();
//        filter.doFilter(request, response, chain);
//        return response;
//    }
//
//    private void assertRejected(MockHttpServletResponse response, HttpStatus expected) throws Exception {
//        assertThat(response.getStatus()).isEqualTo(expected.value());
//        verify(chain, never()).doFilter(any(), any());   // the request must never reach the controller
//    }
//
//    // ---------- GET is public ----------
//
//    @Test
//    void get_passesThroughWithoutEverCallingAuth() throws Exception {
//        MockHttpServletResponse response = run("GET", null);
//
//        assertThat(response.getStatus()).isEqualTo(200);
//        verify(chain).doFilter(any(), any());
//        verifyNoInteractions(authClient);
//    }
//
//    // ---------- no usable header ----------
//
//    @ParameterizedTest
//    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
//    void writeWithoutHeader_returns401AndNeverCallsAuth(String method) throws Exception {
//        MockHttpServletResponse response = run(method, null);
//
//        assertRejected(response, HttpStatus.UNAUTHORIZED);
//        verifyNoInteractions(authClient);
//    }
//
//    @ParameterizedTest
//    @ValueSource(strings = {"Token abc", "bearer abc", "Basic abc", "Bearerabc"})
//    void writeWithWrongPrefix_returns401AndNeverCallsAuth(String header) throws Exception {
//        MockHttpServletResponse response = run("POST", header);
//
//        assertRejected(response, HttpStatus.UNAUTHORIZED);
//        verifyNoInteractions(authClient);
//    }
//
//    // ---------- valid token ----------
//
//    @ParameterizedTest
//    @ValueSource(strings = {"POST", "PUT", "PATCH"})
//    void writeWithValidUserToken_passesThroughAndSendsTheHeaderAsIs(String method) throws Exception {
//        when(authClient.validateToken("Bearer abc")).thenReturn(user("USER"));
//
//        MockHttpServletResponse response = run(method, "Bearer abc");
//
//        assertThat(response.getStatus()).isEqualTo(200);
//        verify(chain).doFilter(any(), any());
//        verify(authClient).validateToken("Bearer abc");
//    }
//
//    // ---------- delete is admin only ----------
//
//    @Test
//    void delete_asUser_returns403() throws Exception {
//        when(authClient.validateToken("Bearer abc")).thenReturn(user("USER"));
//
//        assertRejected(run("DELETE", "Bearer abc"), HttpStatus.FORBIDDEN);
//    }
//
//    @Test
//    void delete_asAdmin_passesThrough() throws Exception {
//        when(authClient.validateToken("Bearer abc")).thenReturn(user("ADMIN"));
//
//        MockHttpServletResponse response = run("DELETE", "Bearer abc");
//
//        assertThat(response.getStatus()).isEqualTo(200);
//        verify(chain).doFilter(any(), any());
//    }
//
//    @Test
//    void delete_whenRoleIsMissing_returns403NotACrash() throws Exception {
//        when(authClient.validateToken("Bearer abc")).thenReturn(user(null));
//
//        assertRejected(run("DELETE", "Bearer abc"), HttpStatus.FORBIDDEN);
//    }
//
//    // ---------- the auth service misbehaves ----------
//
//    @Test
//    void authSaysTokenIsBad_returns401() throws Exception {
//        when(authClient.validateToken(any())).thenThrow(new HttpClientErrorException(HttpStatus.UNAUTHORIZED));
//
//        assertRejected(run("POST", "Bearer abc"), HttpStatus.UNAUTHORIZED);
//    }
//
//    @Test
//    void authKeepsFailingWith5xx_returns503() throws Exception {
//        when(authClient.validateToken(any())).thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));
//
//        assertRejected(run("POST", "Bearer abc"), HttpStatus.SERVICE_UNAVAILABLE);
//    }
//
//    @Test
//    void authIsUnreachable_returns503() throws Exception {
//        when(authClient.validateToken(any())).thenThrow(new ResourceAccessException("connection refused"));
//
//        assertRejected(run("POST", "Bearer abc"), HttpStatus.SERVICE_UNAVAILABLE);
//    }
//
//    @Test
//    void authAnswersWithNoUserAtAll_returns503AndDoesNotLetTheRequestThrough() throws Exception {
//        when(authClient.validateToken(any())).thenReturn(null);
//
//        assertRejected(run("POST", "Bearer abc"), HttpStatus.SERVICE_UNAVAILABLE);
//    }
//}
