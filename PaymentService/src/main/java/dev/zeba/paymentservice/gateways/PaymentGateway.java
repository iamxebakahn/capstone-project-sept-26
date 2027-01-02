package dev.zeba.paymentservice.gateways;

import dev.zeba.paymentservice.models.Payment;

// What every payment gateway must be able to do. PaymentService talks only to this, never to one gateway directly.
public interface PaymentGateway {

    // A short, unique name: "RAZORPAY", "STRIPE". The registry finds a gateway by this name.
    String name();

    // Ask the gateway for a page where the customer can pay this payment.
    GatewayLink createLink(Payment payment);

    // Ask the gateway what happened to this payment, in our own words.
    GatewayState fetchState(Payment payment);
}