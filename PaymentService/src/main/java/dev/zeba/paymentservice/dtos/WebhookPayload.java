package dev.zeba.paymentservice.dtos;

import com.fasterxml.jackson.annotation.JsonProperty;

// The part of Razorpay's webhook body that we read: the event name, and the id of the payment link.
// We read nothing else from the body (not the amount, not the status). The truth comes from asking Razorpay.
public record WebhookPayload(String event, Payload payload) {

    public record Payload(@JsonProperty("payment_link") LinkEntity paymentLink) {
    }

    public record LinkEntity(Link entity) {
    }

    public record Link(String id) {
    }

    // The id of the payment link this event is about, or null when the event has none.
    public String linkId() {
        if (payload == null || payload.paymentLink() == null || payload.paymentLink().entity() == null) {
            return null;
        }
        return payload.paymentLink().entity().id();
    }
}