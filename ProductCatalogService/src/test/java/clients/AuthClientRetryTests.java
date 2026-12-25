//package clients;
//
//import dev.zeba.productcatalogservice.clients.AuthClient;
//import dev.zeba.productcatalogservice.dto.AuthUserDto;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//import org.springframework.http.MediaType;
//import org.springframework.resilience.annotation.EnableResilientMethods;
//import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
//import org.springframework.test.web.client.ExpectedCount;
//import org.springframework.test.web.client.MockRestServiceServer;
//import org.springframework.web.client.HttpClientErrorException;
//import org.springframework.web.client.HttpServerErrorException;
//import org.springframework.web.client.ResourceAccessException;
//import org.springframework.web.client.RestClient;
//
//import java.io.IOException;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.assertj.core.api.Assertions.assertThatThrownBy;
//import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
//import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
//import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
//
//@SpringJUnitConfig(AuthClientRetryTests.Config.class)
//public class AuthClientRetryTests {
//    private static final String VALIDATE_URL = "http://auth/auth/validateToken";
//    private static final String USER_JSON = "{\"email\":\"zeba@x.com\",\"role\":\"ADMIN\"}";
//
//    // a tiny Spring setup: just the retry switch, a fake auth service, and the real AuthClient
//    @Configuration
//    @EnableResilientMethods
//    static class Config {
//        @Bean RestClient.Builder restClientBuilder() {
//            return RestClient.builder();
//        }
//        @Bean MockRestServiceServer fakeAuthService(RestClient.Builder builder) {
//            return MockRestServiceServer.bindTo(builder).build();
//        }
//        // asking for fakeAuthService here makes Spring wire the fake in BEFORE AuthClient builds its client
//        @Bean AuthClient authClient(RestClient.Builder builder, MockRestServiceServer fakeAuthService) {
//            return new AuthClient(builder, "http://auth");
//        }
//    }
//
//    @Autowired private AuthClient authClient;
//    @Autowired private MockRestServiceServer fakeAuthService;
//
//    @BeforeEach
//    void forgetTheLastTest() {
//        fakeAuthService.reset();
//    }
//
//    @Test
//    void goodToken_isAnsweredOnTheFirstTry() {
//        fakeAuthService.expect(requestTo(VALIDATE_URL))
//                .andExpect(header("Authorization", "Bearer abc"))
//                .andRespond(withSuccess(USER_JSON, MediaType.APPLICATION_JSON));
//
//        AuthUserDto user = authClient.validateToken("Bearer abc");
//
//        assertThat(user.getEmail()).isEqualTo("zeba@x.com");
//        assertThat(user.getRole()).isEqualTo("ADMIN");
//        fakeAuthService.verify();
//    }
//
//    @Test
//    void authFailsTwiceWith503_thenAnswers_theCallerNeverNoticed() {
//        fakeAuthService.expect(requestTo(VALIDATE_URL)).andRespond(withServiceUnavailable());
//        fakeAuthService.expect(requestTo(VALIDATE_URL)).andRespond(withServiceUnavailable());
//        fakeAuthService.expect(requestTo(VALIDATE_URL)).andRespond(withSuccess(USER_JSON, MediaType.APPLICATION_JSON));
//
//        AuthUserDto user = authClient.validateToken("Bearer abc");
//
//        assertThat(user.getEmail()).isEqualTo("zeba@x.com");
//        fakeAuthService.verify();   // all three calls really happened
//    }
//
//    @Test
//    void authKeepsFailingWith503_givesUpAfterTheFirstCallPlusThreeRetries() {
//        fakeAuthService.expect(ExpectedCount.times(4), requestTo(VALIDATE_URL))
//                .andRespond(withServiceUnavailable());
//
//        assertThatThrownBy(() -> authClient.validateToken("Bearer abc"))
//                .isInstanceOf(HttpServerErrorException.class);
//
//        fakeAuthService.verify();   // exactly 4 calls: a 5th would fail the test as unexpected
//    }
//
//    @Test
//    void badToken_401_isNeverRetried() {
//        fakeAuthService.expect(requestTo(VALIDATE_URL)).andRespond(withUnauthorizedRequest());
//
//        assertThatThrownBy(() -> authClient.validateToken("Bearer abc"))
//                .isInstanceOf(HttpClientErrorException.class);
//
//        fakeAuthService.verify();   // exactly 1 call
//    }
//
//    @Test
//    void connectionFailure_isNotRetriedEither() {
//        fakeAuthService.expect(requestTo(VALIDATE_URL)).andRespond(withException(new IOException("connection refused")));
//
//        assertThatThrownBy(() -> authClient.validateToken("Bearer abc"))
//                .isInstanceOf(ResourceAccessException.class);
//
//        fakeAuthService.verify();   // exactly 1 call
//    }
//}