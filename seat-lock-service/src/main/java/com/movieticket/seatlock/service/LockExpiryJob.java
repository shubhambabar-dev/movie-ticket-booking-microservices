package com.movieticket.seatlock.service;

import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.EventTypes;
import com.movieticket.events.payload.SeatLockExpiredPayload;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
public class LockExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(LockExpiryJob.class);

    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final Counter expiredCounter;

    public LockExpiryJob(
            StringRedisTemplate redisTemplate,
            KafkaTemplate<String, Object> kafkaTemplate,
            MeterRegistry meterRegistry
    ) {
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.expiredCounter = meterRegistry.counter("seat.lock.expired");
    }

    @Scheduled(fixedDelayString = "${app.seat-lock.expiry-poll-ms:5000}")
    public void detectExpiredLocks() {
        long nowEpoch = Instant.now().getEpochSecond();
        Set<String> dueMembers = redisTemplate.opsForZSet()
                .rangeByScore(SeatLockService.EXPIRY_ZSET_KEY, 0, nowEpoch);

        if (dueMembers == null || dueMembers.isEmpty()) {
            return;
        }

        // Group expired seats by showId:bookingId
        Map<String, List<String>> expiredByShowAndBooking = new LinkedHashMap<>();
        for (String member : dueMembers) {
            String[] parts = member.split(":", 3);
            if (parts.length != 3) {
                redisTemplate.opsForZSet().remove(SeatLockService.EXPIRY_ZSET_KEY, member);
                continue;
            }
            String showId = parts[0];
            String seatId = parts[1];
            String bookingId = parts[2];

            String lockKey = "lock:" + showId + ":" + seatId;
            String currentOwner = redisTemplate.opsForValue().get(lockKey);

            // Only emit expiry if the Redis lock key is actually gone
            if (currentOwner == null) {
                expiredByShowAndBooking
                        .computeIfAbsent(showId + ":" + bookingId, k -> new ArrayList<>())
                        .add(seatId);
                redisTemplate.opsForZSet().remove(SeatLockService.EXPIRY_ZSET_KEY, member);
            } else if (!currentOwner.startsWith(bookingId + ":")) {
                // Re-locked by another booking; clean stale ZSET entry
                redisTemplate.opsForZSet().remove(SeatLockService.EXPIRY_ZSET_KEY, member);
            }
        }

        for (Map.Entry<String, List<String>> entry : expiredByShowAndBooking.entrySet()) {
            String[] keyParts = entry.getKey().split(":", 2);
            UUID showId = UUID.fromString(keyParts[0]);
            UUID bookingId = UUID.fromString(keyParts[1]);
            List<String> seatIds = entry.getValue();

            EventEnvelope<SeatLockExpiredPayload> event = EventEnvelope.of(
                    EventTypes.SEAT_LOCK_EXPIRED,
                    UUID.randomUUID().toString(),
                    bookingId,
                    null,
                    new SeatLockExpiredPayload(showId, seatIds)
            );
            kafkaTemplate.send(EventTopics.SEAT_LOCK_EXPIRED, showId.toString(), event);
            expiredCounter.increment(seatIds.size());
            log.info("Published seat-lock-expired for bookingId={} showId={} seats={}", bookingId, showId, seatIds);
        }
    }
}
