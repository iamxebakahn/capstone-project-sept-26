package dev.zeba.paymentservice.controllers;

import dev.zeba.paymentservice.gateways.GatewayEvent;
import dev.zeba.paymentservice.gateways.GatewayRegistry;
import dev.zeba.paymentservice.gateways.InvalidWebhookException;
import dev.zeba.paymentservice.gateways.PaymentGateway;
import dev.zeba.paymentservice.services.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// One door for every gateway: /webhooks/razorpay, /webhooks/stripe. The gateway calls it from its own server.
// There is no login token: the signature is the proof. The body is read as a String, exactly as it came,
// because the signature was made from those exact bytes.
// 400 for a bad signature. 200 for everything else that is not our failure, so the gateway does not call again for nothing.
// If we fail ourselves (for example the gateway does not answer our question), the answer is 5xx, and the gateway calls again.
@RestController
@RequestMapping("/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final GatewayRegistry gateways;
    private final PaymentService service;

    @PostMapping("/{gateway}")
    public ResponseEntity<String> receive(@PathVariable String gateway,
                                          @RequestBody String rawBody,
                                          @RequestHeader HttpHeaders headers) {
        PaymentGateway paymentGateway = gateways.get(gateway);
        GatewayEvent event;
        try {
            event = paymentGateway.parseEvent(rawBody, headers);
        } catch (InvalidWebhookException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
        if (event == null) {
            return ResponseEntity.ok("Ignored");
        }
        return ResponseEntity.ok(switch (service.handleEvent(paymentGateway.name(), event, rawBody)) {
            case DONE -> "Done";
            case SEEN_BEFORE -> "Seen before";
            case IGNORED -> "Ignored";
        });
    }
}