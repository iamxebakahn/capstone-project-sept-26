package dev.zeba.paymentservice.services;

import dev.zeba.paymentservice.models.Payment;
import dev.zeba.paymentservice.models.PaymentStatus;
import dev.zeba.paymentservice.repositories.PaymentRepo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

// Every few minutes: ask the gateway about the payments that wait too long. A lost callback or webhook is found here.
@Slf4j
@Component
public class ReconciliationJob {

    private final PaymentRepo repo;
    private final PaymentService service;
    private final long minAgeMinutes;

    public ReconciliationJob(PaymentRepo repo, PaymentService service,
                             @Value("${payment.reconcile.min-age-minutes}") long minAgeMinutes) {
        this.repo = repo;
        this.service = service;
        this.minAgeMinutes = minAgeMinutes;
    }

    @Scheduled(fixedDelayString = "${payment.reconcile.interval}")
    public void run() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(minAgeMinutes));
        List<Payment> waiting = repo.findByStatusAndCreatedAtBefore(PaymentStatus.PENDING, cutoff);

        for (Payment payment : waiting) {
            try {
                service.sync(payment);
            } catch (RuntimeException e) {
                log.warn("Could not check payment {}: {}", payment.getId(), e.getMessage());
            }
        }
        if (!waiting.isEmpty()) {
            log.info("Reconciliation: asked the gateway about {} waiting payments", waiting.size());
        }
    }
}