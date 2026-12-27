package dev.zeba.paymentservice.gateways;

// Razorpay said no, or did not answer. Turned into 502 Bad Gateway later.
public class GatewayException extends RuntimeException {

    public GatewayException(String message) {
        super(message);
    }

    public GatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}