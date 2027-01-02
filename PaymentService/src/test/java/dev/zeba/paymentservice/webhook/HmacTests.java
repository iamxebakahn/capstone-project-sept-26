package dev.zeba.paymentservice.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class HmacTests {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void sameAsOpenssl() {
        assertThat(Hmac.hex(bytes("secret"), "hello"))
                .isEqualTo("88aab3ede8d3adf94d26ab90d3bafd4a2083070c3bcce9c014ee04a443847c0b");
    }

    @Test
    void oneLetterOfTheMessageChanges_theFingerprintIsDifferent() {
        assertThat(Hmac.hex(bytes("secret"), "hellO"))
                .isNotEqualTo(Hmac.hex(bytes("secret"), "hello"));
    }

    @Test
    void oneLetterOfTheSecretChanges_theFingerprintIsDifferent() {
        assertThat(Hmac.hex(bytes("Secret"), "hello"))
                .isNotEqualTo(Hmac.hex(bytes("secret"), "hello"));
    }
}