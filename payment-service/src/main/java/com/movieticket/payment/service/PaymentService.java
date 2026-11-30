package com.movieticket.payment.service;

import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.EventTypes;
import com.movieticket.events.payload.PaymentFailedPayload;
import com.movieticket.events.payload.PaymentSucceededPayload;
import com.movieticket.payment.entity.PaymentEntity;
import com.movieticket.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String webhookSecret;

    public PaymentService(
            PaymentRepository paymentRepository,
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${app.payment.webhook-secret}") String webhookSecret
    ) {
        this.paymentRepository = paymentRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.webhookSecret = webhookSecret;
    }

    public record CreatePaymentRequest(UUID bookingId, BigDecimal amount, boolean simulateFailure) {}

    public record PaymentCallbackRequest(UUID bookingId, String providerRef, boolean success, String reason) {}

    public record PaymentResponse(UUID id, UUID bookingId, BigDecimal amount, String status, String providerRef) {}

    @Transactional
    public PaymentResponse processPayment(UUID userId, CreatePaymentRequest request, String correlationId) {
        Optional<PaymentEntity> existing = paymentRepository.findByBookingId(request.bookingId());
        if (existing.isPresent()) {
            PaymentEntity p = existing.get();
            if (!p.getUserId().equals(userId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            }
            return toResponse(p);
        }

        UUID paymentId = UUID.randomUUID();
        String providerRef = "MOCK-PAY-" + paymentId.toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();
        boolean success = !request.simulateFailure() && request.amount().compareTo(BigDecimal.ZERO) > 0;

        PaymentEntity payment = new PaymentEntity(
                paymentId,
                request.bookingId(),
                userId,
                request.amount(),
                success ? "SUCCEEDED" : "FAILED",
                providerRef,
                now,
                now
        );
        paymentRepository.save(payment);

        if (success) {
            kafkaTemplate.send(
                    EventTopics.PAYMENT_SUCCEEDED,
                    request.bookingId().toString(),
                    EventEnvelope.of(
                            EventTypes.PAYMENT_SUCCEEDED,
                            correlationId,
                            request.bookingId(),
                            userId,
                            new PaymentSucceededPayload(paymentId, request.amount(), providerRef)
                    )
            );
            log.info("Payment succeeded paymentId={} bookingId={}", paymentId, request.bookingId());
        } else {
            kafkaTemplate.send(
                    EventTopics.PAYMENT_FAILED,
                    request.bookingId().toString(),
                    EventEnvelope.of(
                            EventTypes.PAYMENT_FAILED,
                            correlationId,
                            request.bookingId(),
                            userId,
                            new PaymentFailedPayload(paymentId, request.amount(), "Simulated payment failure")
                    )
            );
            log.info("Payment failed paymentId={} bookingId={}", paymentId, request.bookingId());
        }

        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse handleCallback(String signature, PaymentCallbackRequest request, String correlationId) {
        if (signature == null || !MessageDigest.isEqual(
                signature.getBytes(StandardCharsets.UTF_8),
                webhookSecret.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature");
        }

        PaymentEntity payment = paymentRepository.findByBookingId(request.bookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));

        payment.setStatus(request.success() ? "SUCCEEDED" : "FAILED");
        if (request.providerRef() != null) {
            payment.setProviderRef(request.providerRef());
        }
        payment.setUpdatedAt(Instant.now());
        paymentRepository.save(payment);

        if (request.success()) {
            kafkaTemplate.send(
                    EventTopics.PAYMENT_SUCCEEDED,
                    payment.getBookingId().toString(),
                    EventEnvelope.of(
                            EventTypes.PAYMENT_SUCCEEDED,
                            correlationId,
                            payment.getBookingId(),
                            payment.getUserId(),
                            new PaymentSucceededPayload(payment.getId(), payment.getAmount(), payment.getProviderRef())
                    )
            );
        } else {
            kafkaTemplate.send(
                    EventTopics.PAYMENT_FAILED,
                    payment.getBookingId().toString(),
                    EventEnvelope.of(
                            EventTypes.PAYMENT_FAILED,
                            correlationId,
                            payment.getBookingId(),
                            payment.getUserId(),
                            new PaymentFailedPayload(payment.getId(), payment.getAmount(), request.reason())
                    )
            );
        }

        return toResponse(payment);
    }

    @Transactional
    public void processRefund(UUID bookingId, String reason) {
        paymentRepository.findByBookingId(bookingId).ifPresent(payment -> {
            if (!"REFUNDED".equals(payment.getStatus())) {
                payment.setStatus("REFUNDED");
                payment.setUpdatedAt(Instant.now());
                paymentRepository.save(payment);
                log.info("Refunded paymentId={} bookingId={} reason={}", payment.getId(), bookingId, reason);
            }
        });
    }

    private PaymentResponse toResponse(PaymentEntity p) {
        return new PaymentResponse(p.getId(), p.getBookingId(), p.getAmount(), p.getStatus(), p.getProviderRef());
    }
}
