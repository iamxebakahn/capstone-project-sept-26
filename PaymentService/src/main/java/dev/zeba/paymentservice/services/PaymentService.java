package dev.zeba.paymentservice.services;

import dev.zeba.paymentservice.dtos.CreatePaymentRequest;
import dev.zeba.paymentservice.gateways.*;
import dev.zeba.paymentservice.models.Payment;
import dev.zeba.paymentservice.models.PaymentStatus;
import dev.zeba.paymentservice.repositories.PaymentRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.Optional;
import dev.zeba.paymentservice.webhook.WebhookEventStore;
import dev.zeba.paymentservice.gateways.GatewayEvent;

import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    // The payment, and whether this request made it (true) or found an earlier one (false).
    public record Result(Payment payment, boolean created) {
    }
    // What a webhook call did: DONE (our payment moved), SEEN_BEFORE (same event id again), IGNORED (no news for us).
    public enum EventOutcome { DONE, SEEN_BEFORE, IGNORED }
    private final PaymentRepo repo;
    private final GatewayRegistry gateways;
    private final WebhookEventStore events;

    // One payment, but only if it belongs to this user.
    public Payment get(String userId, UUID id) {
        return repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such payment"));
    }

    /*
    // Step 1: save a CREATED row. Step 2: ask Razorpay for a link. Step 3: PENDING, or FAILED.
    public Payment create(String userId, CreatePaymentRequest request) {
        // For now every request gets its own key. In Step 5 the caller sends one.
        String key = UUID.randomUUID().toString();

        Payment payment = repo.saveAndFlush(newPayment(userId, key, request));   // step 1

        try {
            RazorpayGateway.Link link = gateway.createLink(payment);              // step 2
            payment.setGatewayReference(link.id());                                // step 3
            payment.setPaymentUrl(link.shortUrl());
            payment.moveTo(PaymentStatus.PENDING);
        } catch (GatewayException e) {
            payment.setFailureReason(e.getMessage());
            payment.moveTo(PaymentStatus.FAILED);
            repo.save(payment);
            throw e;
        }
        return repo.save(payment);
    }
    */

    public Result create(String userId, String key, CreatePaymentRequest request) {
        // Seen this key before? Then return that payment, and don't create a new one.
        Optional<Payment> earlier = repo.findByUserIdAndIdempotencyKey(userId, key);
        if (earlier.isPresent()) {
            return repeat(earlier.get(), request);
        }
        PaymentGateway gateway = gateways.get(request.gatewayName());   // an unknown gateway is a 400, before anything is saved

        Payment payment = newPayment(userId, key, request, gateway);
        try {
            payment = repo.saveAndFlush(payment);                                   // step 1
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same key arrived at the same moment. The unique key let only one in.
            return repeat(repo.findByUserIdAndIdempotencyKey(userId, key).orElseThrow(), request);
        }

        try {
            GatewayLink link = gateway.createLink(payment);            // step 2
            payment.setGatewayReference(link.id());                                  // step 3
            payment.setPaymentUrl(link.url());
            payment.moveTo(PaymentStatus.PENDING);
        } catch (GatewayException e) {
            payment.setFailureReason(e.getMessage());
            payment.moveTo(PaymentStatus.FAILED);
            repo.save(payment);
            throw e;
        }
        return new Result(repo.save(payment), true);
    }

    // The same key came again. Fine if it's the same payment; a conflict if it's a different one.
    private Result repeat(Payment earlier, CreatePaymentRequest request) {
        if (earlier.getAmount() != request.amount() || !earlier.getOrderRef().equals(request.orderRef())
                || !earlier.getCurrency().equals(request.currencyCode())
                || !earlier.getGateway().equals(request.gatewayName())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This Idempotency-Key was already used for a different payment");
        }
        return new Result(earlier, false);
    }
    // Copies the request into a new row. The status starts as CREATED.
    private Payment newPayment(String userId, String key, CreatePaymentRequest request, PaymentGateway gateway) {
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setIdempotencyKey(key);
        payment.setOrderRef(request.orderRef());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currencyCode());     // was "INR"
        payment.setGateway(gateway.name());              // now the gateway that was chosen
        payment.setDescription(request.description() == null
                ? "Payment for order " + request.orderRef()
                : request.description());
        return payment;
    }

    /*
    // Ask the gateway about one payment, and update our row if the answer changes anything.
    // Only a PENDING payment can still change. PAID, EXPIRED, FAILED and CANCELLED are final, so we don't ask.
    public Payment sync(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return payment;
        }
        GatewayState state = gateway.fetchState(payment);          // the GET call to Razorpay
        return apply(payment, state) ? repo.save(payment) : payment;
    } */
    // Ask the gateway what happened, and move our payment to match. The sync door, the job, and (soon) the webhook
    // all call this. Whoever comes first, the answer is the same, because the gateway is the truth.
    public Payment sync(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return payment;   // only a PENDING payment waits for news
        }
        GatewayState state = gateways.get(payment.getGateway()).fetchState(payment);
        if (!apply(payment, state)) {
            return payment;
        }
        try {
            return repo.save(payment);
        } catch (ObjectOptimisticLockingFailureException e) {
            // Somebody else (the job, a webhook, another sync) changed this payment while we asked. Their answer wins.
            log.info("Payment {} was changed by somebody else first. We read it again.", payment.getId());
            return repo.findById(payment.getId()).orElseThrow();
        }
    }

    // Turns the gateway's state into our status. Returns true when our payment changed.
    private boolean apply(Payment payment, GatewayState state) {
        switch (state.status()) {
            case PAID -> {
                if (state.amountPaid() != payment.getAmount()
                        || !payment.getCurrency().equalsIgnoreCase(state.currency())) {
                    log.warn("Payment {}: the gateway says {} {} paid, we expected {} {}. Not marked as paid.",
                            payment.getId(), state.amountPaid(), state.currency(),
                            payment.getAmount(), payment.getCurrency());
                    return false;
                }
                payment.moveTo(PaymentStatus.PAID);
                payment.setGatewayPaymentId(state.paymentId());
            }
            case EXPIRED -> payment.moveTo(PaymentStatus.EXPIRED);
            case CANCELLED -> payment.moveTo(PaymentStatus.CANCELLED);
            case OPEN -> {
                return false;   // still waiting: nothing to change yet
            }
        }
        log.info("Payment {} moved to {}", payment.getId(), payment.getStatus());
        return true;
    }
    // A webhook arrived: which payment is it about? Ask the gateway (sync), then remember the event.
    public EventOutcome handleEvent(String gateway, GatewayEvent event, String rawBody) {
        if (events.seen(gateway, event.eventId())) {
            return EventOutcome.SEEN_BEFORE;
        }
        EventOutcome outcome = repo.findByGatewayAndGatewayReference(gateway, event.reference())
                .map(payment -> syncAfter(event, payment))
                .orElseGet(() -> unknown(gateway, event));
        events.remember(gateway, event, rawBody);
        return outcome;
    }

    // Asks the gateway about the payment of an event. DONE when our payment moved, IGNORED when there was no news.
    private EventOutcome syncAfter(GatewayEvent event, Payment payment) {
        PaymentStatus before = payment.getStatus();
        if (before == PaymentStatus.EXPIRED || before == PaymentStatus.CANCELLED) {
            log.warn("Webhook event {} is about payment {}, which is already {}. If the customer paid late, this needs a refund.",
                    event.eventId(), payment.getId(), before);
        }
        return sync(payment).getStatus() != before ? EventOutcome.DONE : EventOutcome.IGNORED;
    }

    private EventOutcome unknown(String gateway, GatewayEvent event) {
        log.warn("Webhook event {} is about {} {}, which we do not know.", gateway, event.eventId(), event.reference());
        return EventOutcome.IGNORED;
    }
}