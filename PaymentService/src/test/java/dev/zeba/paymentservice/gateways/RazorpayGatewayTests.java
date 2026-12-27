package dev.zeba.paymentservice.gateways;

import dev.zeba.paymentservice.models.Payment;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class RazorpayGatewayTests {

    private final RestClient.Builder builder = RestClient.builder();
    // a fake Razorpay: it checks what we send and answers what we tell it to
    private final MockRestServiceServer razorpay = MockRestServiceServer.bindTo(builder).build();

    private RazorpayGateway gateway(String keyId, String keySecret) {
        return new RazorpayGateway(builder, "https://api.razorpay.com", keyId, keySecret,
                30, "http://localhost:8082/payments/callback");
    }

    private Payment payment() {
        Payment payment = new Payment();
        payment.setId(UUID.randomUUID());
        payment.setAmount(49900);
        payment.setCurrency("INR");
        payment.setDescription("Order ORD-1");
        return payment;
    }

    @Test
    void createLink_sendsTheSameFieldsAsOurCurl_andReadsIdAndShortUrl() {
        Payment payment = payment();
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("rzp_test_abc:secret".getBytes(StandardCharsets.UTF_8));

        razorpay.expect(requestTo("https://api.razorpay.com/v1/payment_links"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basic))
                .andExpect(jsonPath("$.amount").value(49900))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.reference_id").value(payment.getId().toString()))
                .andExpect(jsonPath("$.callback_method").value("get"))
                .andRespond(withSuccess(
                        "{\"id\":\"plink_123\",\"short_url\":\"https://rzp.io/rzp/abc\",\"status\":\"created\"}",
                        MediaType.APPLICATION_JSON));

        RazorpayGateway.Link link = gateway("rzp_test_abc", "secret").createLink(payment);

        assertThat(link.id()).isEqualTo("plink_123");
        assertThat(link.shortUrl()).isEqualTo("https://rzp.io/rzp/abc");
        razorpay.verify();   // the request really was sent, exactly once
    }

    @Test
    void createLink_whenRazorpaySaysNo_throwsGatewayExceptionWithRazorpaysReason() {
        razorpay.expect(requestTo("https://api.razorpay.com/v1/payment_links"))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"description\":\"payment link with given reference_id already exists\"}}"));

        assertThatThrownBy(() -> gateway("rzp_test_abc", "secret").createLink(payment()))
                .isInstanceOf(GatewayException.class)
                .hasMessageContaining("Razorpay answered 400")
                .hasMessageContaining("already exists");
    }

    @Test
    void createLink_withoutKeys_failsAtOnce_andSendsNothing() {
        assertThatThrownBy(() -> gateway("", "").createLink(payment()))
                .isInstanceOf(GatewayException.class)
                .hasMessage("RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET are not set");

        razorpay.verify();   // no request was expected, and none was sent
    }
}