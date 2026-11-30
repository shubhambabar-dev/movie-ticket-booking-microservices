package com.movieticket.booking.kafka;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.booking.entity.ProcessedEventEntity;
import com.movieticket.booking.repository.ProcessedEventRepository;
import com.movieticket.booking.service.BookingService;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.payload.PaymentFailedPayload;
import com.movieticket.events.payload.PaymentSucceededPayload;
import com.movieticket.events.payload.SeatLockConfirmedPayload;
import com.movieticket.events.payload.SeatLockExpiredPayload;
import com.movieticket.events.payload.SeatLockFailedPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Component
public class BookingKafkaConsumers {

    private static final Logger log = LoggerFactory.getLogger(BookingKafkaConsumers.class);

    private final BookingService bookingService;
    private final ProcessedEventRepository processedEventRepository;
    private final ObjectMapper objectMapper;

    public BookingKafkaConsumers(
            BookingService bookingService,
            ProcessedEventRepository processedEventRepository,
            ObjectMapper objectMapper
    ) {
        this.bookingService = bookingService;
        this.processedEventRepository = processedEventRepository;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.SEAT_LOCK_CONFIRMED, groupId = "booking-service")
    @Transactional
    public void onSeatLockConfirmed(EventEnvelope<Object> raw) {
        if (alreadyProcessed(raw.eventId())) return;
        EventEnvelope<SeatLockConfirmedPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        bookingService.handleLockConfirmed(event.bookingId(), event.payload().lockExpiresAt());
        markProcessed(event.eventId(), EventTopics.SEAT_LOCK_CONFIRMED);
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.SEAT_LOCK_FAILED, groupId = "booking-service")
    @Transactional
    public void onSeatLockFailed(EventEnvelope<Object> raw) {
        if (alreadyProcessed(raw.eventId())) return;
        EventEnvelope<SeatLockFailedPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        bookingService.handleLockFailed(event.bookingId(), event.payload().reason(), event.correlationId());
        markProcessed(event.eventId(), EventTopics.SEAT_LOCK_FAILED);
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.SEAT_LOCK_EXPIRED, groupId = "booking-service")
    @Transactional
    public void onSeatLockExpired(EventEnvelope<Object> raw) {
        if (alreadyProcessed(raw.eventId())) return;
        EventEnvelope<SeatLockExpiredPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        bookingService.handleLockExpired(event.bookingId(), event.correlationId());
        markProcessed(event.eventId(), EventTopics.SEAT_LOCK_EXPIRED);
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.PAYMENT_SUCCEEDED, groupId = "booking-service")
    @Transactional
    public void onPaymentSucceeded(EventEnvelope<Object> raw) {
        if (alreadyProcessed(raw.eventId())) return;
        EventEnvelope<PaymentSucceededPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        bookingService.handlePaymentSucceeded(
                event.bookingId(),
                event.payload().paymentId(),
                event.payload().amount(),
                event.correlationId()
        );
        markProcessed(event.eventId(), EventTopics.PAYMENT_SUCCEEDED);
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlq")
    @KafkaListener(topics = EventTopics.PAYMENT_FAILED, groupId = "booking-service")
    @Transactional
    public void onPaymentFailed(EventEnvelope<Object> raw) {
        if (alreadyProcessed(raw.eventId())) return;
        EventEnvelope<PaymentFailedPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        log.info("Payment failed for bookingId={} reason={}", event.bookingId(), event.payload().reason());
        markProcessed(event.eventId(), EventTopics.PAYMENT_FAILED);
    }

    private boolean alreadyProcessed(UUID eventId) {
        return eventId != null && processedEventRepository.existsById(eventId);
    }

    private void markProcessed(UUID eventId, String consumer) {
        if (eventId != null) {
            processedEventRepository.save(new ProcessedEventEntity(eventId, consumer, Instant.now()));
        }
    }
}
