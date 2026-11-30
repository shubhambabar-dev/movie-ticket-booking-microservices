package com.movieticket.notification.kafka;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.payload.BookingEventPayload;
import com.movieticket.events.payload.SeatLockExpiredPayload;
import com.movieticket.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class NotificationKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationKafkaConsumer.class);

    private final NotificationService notificationService;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public NotificationKafkaConsumer(
            NotificationService notificationService,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this.notificationService = notificationService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlq"
    )
    @KafkaListener(topics = EventTopics.BOOKING_EVENTS, groupId = "notification-service")
    public void onBookingEvent(EventEnvelope<Object> raw) {
        EventEnvelope<BookingEventPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        notificationService.sendBookingNotification(event);
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlq"
    )
    @KafkaListener(topics = EventTopics.SEAT_LOCK_EXPIRED, groupId = "notification-service")
    public void onSeatLockExpired(EventEnvelope<Object> raw) {
        EventEnvelope<SeatLockExpiredPayload> event = objectMapper.convertValue(raw, new TypeReference<>() {});
        notificationService.sendLockExpiredNotification(event);
    }

    @DltHandler
    public void handleDlt(
            Object payload,
            @Header(value = KafkaHeaders.RECEIVED_TOPIC, required = false) String topic,
            @Header(value = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String errorMessage
    ) {
        log.error("[DLQ] Failed notification message from topic={} error={} payload={}", topic, errorMessage, payload);
        kafkaTemplate.send(EventTopics.BOOKING_EVENTS_DLQ, Map.of(
                "originalTopic", topic != null ? topic : "unknown",
                "error", errorMessage != null ? errorMessage : "unknown",
                "payload", String.valueOf(payload)
        ));
    }
}
