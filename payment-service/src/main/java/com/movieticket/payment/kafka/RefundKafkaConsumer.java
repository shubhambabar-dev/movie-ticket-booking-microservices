package com.movieticket.payment.kafka;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.payload.PaymentRefundRequestedPayload;
import com.movieticket.payment.entity.ProcessedEventEntity;
import com.movieticket.payment.repository.ProcessedEventRepository;
import com.movieticket.payment.service.PaymentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class RefundKafkaConsumer {

    private final PaymentService paymentService;
    private final ProcessedEventRepository processedEventRepository;
    private final ObjectMapper objectMapper;

    public RefundKafkaConsumer(
            PaymentService paymentService,
            ProcessedEventRepository processedEventRepository,
            ObjectMapper objectMapper
    ) {
        this.paymentService = paymentService;
        this.processedEventRepository = processedEventRepository;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.PAYMENT_REFUND_REQUESTED, groupId = "payment-service")
    @Transactional
    public void onRefundRequested(EventEnvelope<Object> raw) {
        if (raw.eventId() != null && processedEventRepository.existsById(raw.eventId())) {
            return;
        }
        EventEnvelope<PaymentRefundRequestedPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        paymentService.processRefund(event.bookingId(), event.payload().reason());
        if (event.eventId() != null) {
            processedEventRepository.save(new ProcessedEventEntity(event.eventId(), EventTopics.PAYMENT_REFUND_REQUESTED, Instant.now()));
        }
    }
}
