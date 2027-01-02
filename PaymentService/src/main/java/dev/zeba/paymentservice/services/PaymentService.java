package dev.zeba.paymentservice.services;

import dev.zeba.paymentservice.dtos.CreatePaymentRequest;
import dev.zeba.paymentservice.gateways.GatewayException;
import dev.zeba.paymentservice.gateways.GatewayLink;
import dev.zeba.paymentservice.gateways.RazorpayGateway;
import dev.zeba.paymentservice.models.Payment;
import dev.zeba.paymentservice.models.PaymentStatus;
import dev.zeba.paymentservice.repositories.PaymentRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.Optional;
import dev.zeba.paymentservice.gateways.GatewayState;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    // The payment, and whether this request made it (true) or found an earlier one (false).
    public record Result(Payment payment, boolean created) {
    }
    private final PaymentRepo repo;
    private final RazorpayGateway gateway;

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

        Payment payment = newPayment(userId, key, request);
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
        if (earlier.getAmount() != request.amount() || !earlier.getOrderRef().equals(request.orderRef())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This Idempotency-Key was already used for a different payment");
        }
        return new Result(earlier, false);
    }
    // Copies the request into a new row. The status starts as CREATED.
    private Payment newPayment(String userId, String key, CreatePaymentRequest request) {
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setIdempotencyKey(key);
        payment.setOrderRef(request.orderRef());
        payment.setAmount(request.amount());
        payment.setCurrency("INR");
        payment.setGateway(gateway.name());
        payment.setDescription(request.description() == null
                ? "Payment for order " + request.orderRef()
                : request.description());
        return payment;
    }

    // Ask the gateway about one payment, and update our row if the answer changes anything.
    // Only a PENDING payment can still change. PAID, EXPIRED, FAILED and CANCELLED are final, so we don't ask.
    public Payment sync(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return payment;
        }
        GatewayState state = gateway.fetchState(payment);          // the GET call to Razorpay
        return apply(payment, state) ? repo.save(payment) : payment;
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
}