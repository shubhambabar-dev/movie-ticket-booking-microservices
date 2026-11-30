package com.movieticket.seatlock.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.EventTypes;
import com.movieticket.events.payload.SeatLockConfirmedPayload;
import com.movieticket.events.payload.SeatLockFailedPayload;
import com.movieticket.events.payload.SeatLockRequestedPayload;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class SeatLockService {

    private static final Logger log = LoggerFactory.getLogger(SeatLockService.class);
    public static final String EXPIRY_ZSET_KEY = "lock-expiry";
    private static final String LOCK_KEY_PREFIX = "lock:";
    private static final String IDEM_KEY_PREFIX = "idem:lock:";

    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final DefaultRedisScript<List> lockSeatsScript;
    private final DefaultRedisScript<Long> releaseSeatsScript;
    private final long defaultTtlSeconds;
    private final Counter lockSuccessCounter;
    private final Counter lockFailureCounter;

    public SeatLockService(
            StringRedisTemplate redisTemplate,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry,
            @Value("${app.seat-lock.default-ttl-seconds:300}") long defaultTtlSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.defaultTtlSeconds = defaultTtlSeconds;

        this.lockSeatsScript = new DefaultRedisScript<>();
        this.lockSeatsScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/lock-seats.lua")));
        this.lockSeatsScript.setResultType(List.class);

        this.releaseSeatsScript = new DefaultRedisScript<>();
        this.releaseSeatsScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/release-seats.lua")));
        this.releaseSeatsScript.setResultType(Long.class);

        this.lockSuccessCounter = meterRegistry.counter("seat.lock.success");
        this.lockFailureCounter = meterRegistry.counter("seat.lock.failure");
    }

    public void processLockRequest(EventEnvelope<SeatLockRequestedPayload> envelope) {
        UUID bookingId = envelope.bookingId();
        UUID userId = envelope.userId();
        SeatLockRequestedPayload payload = envelope.payload();
        String idemKey = IDEM_KEY_PREFIX + bookingId;

        String cachedResult = redisTemplate.opsForValue().get(idemKey);
        if (cachedResult != null) {
            log.info("Idempotent replay for bookingId={}", bookingId);
            replayResult(envelope, cachedResult);
            return;
        }

        long ttl = payload.ttlSeconds() > 0 ? payload.ttlSeconds() : defaultTtlSeconds;
        Instant expiresAt = Instant.now().plusSeconds(ttl);
        String owner = bookingId + ":" + userId;

        List<String> keys = payload.seatIds().stream()
                .map(seatId -> LOCK_KEY_PREFIX + payload.showId() + ":" + seatId)
                .toList();

        List<String> args = new ArrayList<>();
        args.add(owner);
        args.add(String.valueOf(ttl));
        args.add(String.valueOf(expiresAt.getEpochSecond()));
        args.add(EXPIRY_ZSET_KEY);
        args.add(payload.showId().toString());
        args.add(bookingId.toString());
        args.addAll(payload.seatIds());

        @SuppressWarnings("unchecked")
        List<Object> result = redisTemplate.execute(lockSeatsScript, keys, args.toArray());

        if (result != null && !result.isEmpty() && "OK".equals(String.valueOf(result.get(0)))) {
            SeatLockConfirmedPayload confirmed = new SeatLockConfirmedPayload(
                    payload.showId(),
                    payload.seatIds(),
                    expiresAt
            );
            EventEnvelope<SeatLockConfirmedPayload> out = EventEnvelope.of(
                    EventTypes.SEAT_LOCK_CONFIRMED,
                    envelope.correlationId(),
                    bookingId,
                    userId,
                    confirmed
            );
            cacheIdem(idemKey, "CONFIRMED", confirmed);
            lockSuccessCounter.increment();
            kafkaTemplate.send(EventTopics.SEAT_LOCK_CONFIRMED, payload.showId().toString(), out);
            log.info("Locked seats {} for bookingId={} showId={}", payload.seatIds(), bookingId, payload.showId());
        } else {
            List<String> conflicts = new ArrayList<>();
            if (result != null && result.size() > 1) {
                for (int i = 1; i < result.size(); i++) {
                    conflicts.add(String.valueOf(result.get(i)));
                }
            }
            SeatLockFailedPayload failed = new SeatLockFailedPayload(
                    payload.showId(),
                    payload.seatIds(),
                    conflicts,
                    "One or more seats are already locked"
            );
            EventEnvelope<SeatLockFailedPayload> out = EventEnvelope.of(
                    EventTypes.SEAT_LOCK_FAILED,
                    envelope.correlationId(),
                    bookingId,
                    userId,
                    failed
            );
            cacheIdem(idemKey, "FAILED", failed);
            lockFailureCounter.increment();
            kafkaTemplate.send(EventTopics.SEAT_LOCK_FAILED, payload.showId().toString(), out);
            log.info("Lock failed for bookingId={} showId={} conflicts={}", bookingId, payload.showId(), conflicts);
        }
    }

    public long releaseSeats(UUID showId, List<String> seatIds, UUID bookingId, UUID userId) {
        if (seatIds == null || seatIds.isEmpty()) {
            return 0;
        }
        String owner = bookingId + ":" + userId;
        List<String> keys = seatIds.stream()
                .map(seatId -> LOCK_KEY_PREFIX + showId + ":" + seatId)
                .toList();

        List<String> args = new ArrayList<>();
        args.add(owner);
        args.add(EXPIRY_ZSET_KEY);
        args.add(showId.toString());
        args.add(bookingId.toString());
        args.addAll(seatIds);

        Long released = redisTemplate.execute(releaseSeatsScript, keys, args.toArray());
        return released != null ? released : 0L;
    }

    public List<String> getLockedSeats(UUID showId) {
        String prefix = LOCK_KEY_PREFIX + showId + ":";
        List<String> locked = new ArrayList<>();
        ScanOptions options = ScanOptions.scanOptions().match(prefix + "*").count(200).build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                locked.add(key.substring(prefix.length()));
            }
        }
        return locked;
    }

    private void cacheIdem(String key, String status, Object payload) {
        try {
            String json = status + "|" + objectMapper.writeValueAsString(payload);
            redisTemplate.opsForValue().set(key, json, Duration.ofHours(1));
        } catch (Exception e) {
            log.warn("Failed to cache idempotency result for key={}", key, e);
        }
    }

    private void replayResult(EventEnvelope<SeatLockRequestedPayload> envelope, String cached) {
        try {
            int sep = cached.indexOf('|');
            String status = cached.substring(0, sep);
            String json = cached.substring(sep + 1);
            String showKey = envelope.payload().showId().toString();
            if ("CONFIRMED".equals(status)) {
                SeatLockConfirmedPayload payload = objectMapper.readValue(json, SeatLockConfirmedPayload.class);
                kafkaTemplate.send(EventTopics.SEAT_LOCK_CONFIRMED, showKey,
                        EventEnvelope.of(EventTypes.SEAT_LOCK_CONFIRMED, envelope.correlationId(), envelope.bookingId(), envelope.userId(), payload));
            } else {
                SeatLockFailedPayload payload = objectMapper.readValue(json, SeatLockFailedPayload.class);
                kafkaTemplate.send(EventTopics.SEAT_LOCK_FAILED, showKey,
                        EventEnvelope.of(EventTypes.SEAT_LOCK_FAILED, envelope.correlationId(), envelope.bookingId(), envelope.userId(), payload));
            }
        } catch (Exception e) {
            log.error("Failed to replay cached lock result for bookingId={}", envelope.bookingId(), e);
        }
    }
}
