package com.movieticket.seatlock.kafka;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.payload.SeatLockRequestedPayload;
import com.movieticket.seatlock.service.SeatLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Component
public class SeatLockKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(SeatLockKafkaConsumer.class);
    private final SeatLockService seatLockService;
    private final ObjectMapper objectMapper;

    public SeatLockKafkaConsumer(SeatLockService seatLockService, ObjectMapper objectMapper) {
        this.seatLockService = seatLockService;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlq"
    )
    @KafkaListener(topics = EventTopics.SEAT_LOCK_REQUESTED, groupId = "seat-lock-service")
    public void onSeatLockRequested(EventEnvelope<Object> rawEnvelope) {
        EventEnvelope<SeatLockRequestedPayload> envelope = objectMapper.convertValue(
                rawEnvelope,
                new TypeReference<EventEnvelope<SeatLockRequestedPayload>>() {}
        );
        log.info("Received seat-lock-requested bookingId={} showId={}",
                envelope.bookingId(), envelope.payload().showId());
        seatLockService.processLockRequest(envelope);
    }
}
