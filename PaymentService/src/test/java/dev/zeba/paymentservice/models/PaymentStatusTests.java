package dev.zeba.paymentservice.models;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class PaymentStatusTests {

    @Test
    void allowedMoves() {
        assertThat(PaymentStatus.CREATED.canMoveTo(PaymentStatus.PENDING)).isTrue();
        assertThat(PaymentStatus.CREATED.canMoveTo(PaymentStatus.FAILED)).isTrue();
        assertThat(PaymentStatus.PENDING.canMoveTo(PaymentStatus.PAID)).isTrue();
        assertThat(PaymentStatus.PENDING.canMoveTo(PaymentStatus.EXPIRED)).isTrue();
        assertThat(PaymentStatus.PENDING.canMoveTo(PaymentStatus.CANCELLED)).isTrue();
    }

    @Test
    void skippingAStepIsNotAllowed() {
        // must go through PENDING (get a link) before it can be PAID
        assertThat(PaymentStatus.CREATED.canMoveTo(PaymentStatus.PAID)).isFalse();
    }

    @Test
    void finalStatesNeverChange() {
        for (PaymentStatus next : PaymentStatus.values()) {
            assertThat(PaymentStatus.PAID.canMoveTo(next)).isFalse();
            assertThat(PaymentStatus.EXPIRED.canMoveTo(next)).isFalse();
            assertThat(PaymentStatus.CANCELLED.canMoveTo(next)).isFalse();
            assertThat(PaymentStatus.FAILED.canMoveTo(next)).isFalse();
        }
    }
}