package dev.zeba.paymentservice.services;

import dev.zeba.paymentservice.dtos.CreatePaymentRequest;
import dev.zeba.paymentservice.gateways.GatewayException;
import dev.zeba.paymentservice.gateways.RazorpayGateway;
import dev.zeba.paymentservice.models.Payment;
import dev.zeba.paymentservice.models.PaymentStatus;
import dev.zeba.paymentservice.repositories.PaymentRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepo repo;
    private final RazorpayGateway gateway;

    // One payment, but only if it belongs to this user.
    public Payment get(String userId, UUID id) {
        return repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such payment"));
    }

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

    // Copies the request into a new row. The status starts as CREATED.
    private Payment newPayment(String userId, String key, CreatePaymentRequest request) {
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setIdempotencyKey(key);
        payment.setOrderRef(request.orderRef());
        payment.setAmount(request.amount());
        payment.setCurrency("INR");
        payment.setDescription(request.description() == null
                ? "Payment for order " + request.orderRef()
                : request.description());
        return payment;
    }
}