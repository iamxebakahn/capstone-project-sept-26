package dev.zeba.paymentservice.models;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class PaymentTests {

    @Test
    void newPaymentStartsAsCreated() {
        assertThat(new Payment().getStatus()).isEqualTo(PaymentStatus.CREATED);
    }

    @Test
    void allowedMove_changesTheStatus() {
        Payment payment = new Payment();

        payment.moveTo(PaymentStatus.PENDING);
        payment.moveTo(PaymentStatus.PAID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void forbiddenMove_isRefused_andTheStatusStaysTheSame() {
        Payment payment = new Payment();
        payment.moveTo(PaymentStatus.PENDING);
        payment.moveTo(PaymentStatus.EXPIRED);

        assertThatThrownBy(() -> payment.moveTo(PaymentStatus.PAID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("A payment cannot move from EXPIRED to PAID");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.EXPIRED);
    }
}