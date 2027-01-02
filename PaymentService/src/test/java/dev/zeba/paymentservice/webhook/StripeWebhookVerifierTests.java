package dev.zeba.paymentservice.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class StripeWebhookVerifierTests {

    private static final String SECRET = "whsec_test";
    private final StripeWebhookVerifier verifier = new StripeWebhookVerifier(SECRET, 300);

    private final String body = "{\"id\":\"evt_1\",\"type\":\"checkout.session.completed\"}";
    private final Instant now = Instant.ofEpochSecond(1_800_000_000L);

    // What Stripe would send: t=<time>,v1=<HMAC of "time.body">
    private String header(long t, String signedBody, String secret) {
        String sig = Hmac.hex(secret.getBytes(StandardCharsets.UTF_8), t + "." + signedBody);
        return "t=" + t + ",v1=" + sig;
    }

    @Test
    void realSignature_isAccepted() {
        assertThat(verifier.matches(body, header(now.getEpochSecond(), body, SECRET), now)).isTrue();
    }

    @Test
    void changedBody_isRefused() {
        String signedForOtherBody = header(now.getEpochSecond(), body, SECRET);
        assertThat(verifier.matches(body.replace("evt_1", "evt_2"), signedForOtherBody, now)).isFalse();
    }

    @Test
    void wrongSecret_isRefused() {
        assertThat(verifier.matches(body, header(now.getEpochSecond(), body, "whsec_attacker"), now)).isFalse();
    }

    @Test
    void oldCall_isRefused_evenWithARealSignature() {
        long tenMinutesAgo = now.getEpochSecond() - 600;
        assertThat(verifier.matches(body, header(tenMinutesAgo, body, SECRET), now)).isFalse();
    }

    @Test
    void missingOrBrokenHeader_isRefused() {
        assertThat(verifier.matches(body, null, now)).isFalse();
        assertThat(verifier.matches(body, "garbage", now)).isFalse();
        assertThat(verifier.matches(body, "t=abc,v1=123", now)).isFalse();
    }
}