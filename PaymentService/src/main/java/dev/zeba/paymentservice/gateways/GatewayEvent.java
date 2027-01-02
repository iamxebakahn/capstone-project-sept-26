package dev.zeba.paymentservice.gateways;

// A webhook message, after its signature was checked: which event it is, and which link or session it is about.
// Nothing else is read from the body. The truth comes from asking the gateway.
public record GatewayEvent(String eventId, String type, String reference) {
}