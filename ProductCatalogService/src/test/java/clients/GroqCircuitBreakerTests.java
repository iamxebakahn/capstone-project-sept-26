package clients;

import dev.zeba.productcatalogservice.clients.GroqClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.ExpectedCount;
import java.util.concurrent.atomic.AtomicInteger;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// loads your real application.properties (the resilience4j.* numbers); only the Groq url and key are overridden
@SpringBootTest(classes = GroqCircuitBreakerTests.Config.class,
        properties = {"groq.url=http://groq", "groq.api-key=test-key"})
public class GroqCircuitBreakerTests {
    private static final Map<String, Object> BODY = Map.of("model", "any");

    @Configuration
    @EnableAspectJAutoProxy                                    // makes the @CircuitBreaker annotation do something
    @ImportAutoConfiguration(CircuitBreakerAutoConfiguration.class)   // the real Resilience4j setup, reading your properties
    static class Config {
        @Bean RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }
        @Bean MockRestServiceServer fakeGroq(RestClient.Builder builder) {
            return MockRestServiceServer.bindTo(builder).build();
        }
        @Bean GroqClient groqClient(RestClient.Builder builder, MockRestServiceServer fakeGroq,
                                    @Value("${groq.url}") String url, @Value("${groq.api-key}") String apiKey) {
            return new GroqClient(builder, url, apiKey);
        }
    }

    @Autowired private GroqClient groqClient;
    @Autowired private MockRestServiceServer fakeGroq;
    @Autowired private CircuitBreakerRegistry registry;

    private CircuitBreaker breaker() {
        return registry.circuitBreaker("groq");
    }

    // the breaker remembers across tests, so every test starts with a fresh, closed one
    private boolean groqIsHealthy = true;
    private final AtomicInteger requestsThatReachedGroq = new AtomicInteger();

    @BeforeEach
    void startFresh() {
        breaker().reset();
        fakeGroq.reset();
        requestsThatReachedGroq.set(0);
        // one standing rule instead of one expectation per call:
        // the fake answers whatever groqIsHealthy says, as many times as it is asked
        fakeGroq.expect(ExpectedCount.manyTimes(), anything()).andRespond(request -> {
            requestsThatReachedGroq.incrementAndGet();
            return groqIsHealthy
                    ? withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON).createResponse(request)
                    : withServerError().createResponse(request);
        });
    }

    private void callThatFails() {
        groqIsHealthy = false;
        assertThatThrownBy(() -> groqClient.chat(BODY)).isInstanceOf(HttpServerErrorException.class);
    }

    private void callThatWorks() {
        groqIsHealthy = true;
        assertThat(groqClient.chat(BODY).getChoices()).isEmpty();
    }

    @Test
    void healthyGroq_answersAndTheCircuitStaysClosed() {
        callThatWorks();

        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void fiveFailuresInARow_opensTheCircuit_andTheSixthCallNeverReachesGroq() {
        for (int i = 0; i < 5; i++) {
            callThatFails();
        }

        assertThatThrownBy(() -> groqClient.chat(BODY)).isInstanceOf(CallNotPermittedException.class);
        assertThat(requestsThatReachedGroq.get()).isEqualTo(5);   // the 6th was refused before any request was sent
    }

    @Test
    void threeFailuresOutOfFive_is60Percent_soTheCircuitOpens() {
        callThatFails();
        callThatFails();
        callThatFails();
        callThatWorks();
        callThatWorks();

        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    void twoFailuresOutOfFive_is40Percent_soTheCircuitStaysClosed() {
        callThatFails();
        callThatFails();
        callThatWorks();
        callThatWorks();
        callThatWorks();

        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void afterTheWait_threeGoodTrialCalls_closeTheCircuitAgain() {
        for (int i = 0; i < 5; i++) {
            callThatFails();
        }
        breaker().transitionToHalfOpenState();   // skip the real 15 second wait

        callThatWorks();
        callThatWorks();
        callThatWorks();

        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}