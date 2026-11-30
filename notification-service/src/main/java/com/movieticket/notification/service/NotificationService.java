package com.movieticket.notification.service;

import com.movieticket.events.EventEnvelope;
import com.movieticket.events.payload.BookingEventPayload;
import com.movieticket.events.payload.SeatLockExpiredPayload;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final String IDEM_PREFIX = "idem:notif:";

    private final StringRedisTemplate redisTemplate;
    private final Counter sentCounter;

    public NotificationService(StringRedisTemplate redisTemplate, MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.sentCounter = meterRegistry.counter("notification.sent");
    }

    public void sendBookingNotification(EventEnvelope<BookingEventPayload> event) {
        if (!acquireIdempotencyLock(event.eventId())) {
            log.info("Duplicate notification skipped for eventId={}", event.eventId());
            return;
        }
        BookingEventPayload p = event.payload();
        log.info("[NOTIFICATION] type={} bookingId={} bookingRef={} userId={} showId={} seats={} status={} reason={}",
                event.eventType(), event.bookingId(), p.bookingRef(), event.userId(),
                p.showId(), p.seatIds(), p.status(), p.reason());
        sentCounter.increment();
    }

    public void sendLockExpiredNotification(EventEnvelope<SeatLockExpiredPayload> event) {
        if (!acquireIdempotencyLock(event.eventId())) {
            log.info("Duplicate expiry notification skipped for eventId={}", event.eventId());
            return;
        }
        SeatLockExpiredPayload p = event.payload();
        log.info("[NOTIFICATION] type={} bookingId={} showId={} expiredSeats={}",
                event.eventType(), event.bookingId(), p.showId(), p.seatIds());
        sentCounter.increment();
    }

    private boolean acquireIdempotencyLock(UUID eventId) {
        if (eventId == null) {
            return true;
        }
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(IDEM_PREFIX + eventId, "1", Duration.ofHours(24));
        return Boolean.TRUE.equals(acquired);
    }
}
