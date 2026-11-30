package com.movieticket.booking.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movieticket.booking.client.CatalogClient;
import com.movieticket.booking.client.SeatLockClient;
import com.movieticket.booking.domain.BookingStateMachine;
import com.movieticket.booking.domain.BookingStatus;
import com.movieticket.booking.dto.BookingDtos.*;
import com.movieticket.booking.entity.BookingEntity;
import com.movieticket.booking.entity.BookingSeatEntity;
import com.movieticket.booking.entity.OutboxEventEntity;
import com.movieticket.booking.repository.BookingRepository;
import com.movieticket.booking.repository.BookingSeatRepository;
import com.movieticket.booking.repository.OutboxEventRepository;
import com.movieticket.events.EventEnvelope;
import com.movieticket.events.EventTopics;
import com.movieticket.events.EventTypes;
import com.movieticket.events.payload.BookingEventPayload;
import com.movieticket.events.payload.PaymentRefundRequestedPayload;
import com.movieticket.events.payload.SeatLockRequestedPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final BookingStateMachine stateMachine;
    private final CatalogClient catalogClient;
    private final SeatLockClient seatLockClient;
    private final ObjectMapper objectMapper;
    private final long lockTtlSeconds;

    public BookingService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            OutboxEventRepository outboxEventRepository,
            BookingStateMachine stateMachine,
            CatalogClient catalogClient,
            SeatLockClient seatLockClient,
            ObjectMapper objectMapper,
            @Value("${app.booking.lock-ttl-seconds:300}") long lockTtlSeconds
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.stateMachine = stateMachine;
        this.catalogClient = catalogClient;
        this.seatLockClient = seatLockClient;
        this.objectMapper = objectMapper;
        this.lockTtlSeconds = lockTtlSeconds;
    }

    @Transactional
    public BookingResponse createBooking(UUID userId, String idempotencyKey, CreateBookingRequest request, String correlationId) {
        Optional<BookingEntity> existing = bookingRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        CatalogClient.ShowDetailDto show = catalogClient.getShowDetail(request.showId());
        if (show.startTime().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Show has already started");
        }

        Map<String, CatalogClient.SeatDto> seatMap = show.seats().stream()
                .collect(Collectors.toMap(CatalogClient.SeatDto::seatId, s -> s));

        List<String> distinctSeats = request.seatIds().stream().distinct().toList();
        for (String seatId : distinctSeats) {
            if (!seatMap.containsKey(seatId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid seatId: " + seatId);
            }
        }

        if (bookingSeatRepository.existsByShowIdAndSeatIdInAndStatus(request.showId(), distinctSeats, "CONFIRMED")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "One or more seats are already confirmed");
        }

        BigDecimal totalAmount = distinctSeats.stream()
                .map(seatId -> seatMap.get(seatId).price())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        UUID bookingId = UUID.randomUUID();
        String bookingRef = "BK-" + bookingId.toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        BookingEntity booking = new BookingEntity(
                bookingId,
                bookingRef,
                userId,
                request.showId(),
                BookingStatus.PENDING_LOCK,
                totalAmount,
                idempotencyKey,
                now,
                now
        );
        bookingRepository.save(booking);

        List<BookingSeatEntity> seatEntities = distinctSeats.stream()
                .map(seatId -> new BookingSeatEntity(
                        UUID.randomUUID(),
                        bookingId,
                        request.showId(),
                        seatId,
                        seatMap.get(seatId).price(),
                        "PENDING"
                ))
                .toList();
        bookingSeatRepository.saveAll(seatEntities);

        SeatLockRequestedPayload lockPayload = new SeatLockRequestedPayload(
                request.showId(),
                distinctSeats,
                idempotencyKey,
                lockTtlSeconds
        );
        enqueueOutbox(
                bookingId,
                EventTopics.SEAT_LOCK_REQUESTED,
                request.showId().toString(),
                EventTypes.SEAT_LOCK_REQUESTED,
                EventEnvelope.of(EventTypes.SEAT_LOCK_REQUESTED, correlationId, bookingId, userId, lockPayload)
        );

        log.info("Created bookingId={} ref={} userId={} showId={} seats={}",
                bookingId, bookingRef, userId, request.showId(), distinctSeats);
        return toResponse(booking, seatEntities);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID userId, UUID bookingId) {
        BookingEntity booking = findOwnedBooking(userId, bookingId);
        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getUserBookings(UUID userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public BookingResponse cancelBooking(UUID userId, UUID bookingId, String correlationId) {
        BookingEntity booking = findOwnedBooking(userId, bookingId);
        BookingStatus previousStatus = booking.getStatus();
        BookingStatus nextStatus = stateMachine.transition(previousStatus, BookingStatus.CANCELLED);

        List<BookingSeatEntity> seats = bookingSeatRepository.findByBookingId(bookingId);
        List<String> seatIds = seats.stream().map(BookingSeatEntity::getSeatId).toList();

        booking.setStatus(nextStatus);
        booking.setUpdatedAt(Instant.now());
        bookingRepository.save(booking);

        for (BookingSeatEntity seat : seats) {
            seat.setStatus("CANCELLED");
        }
        bookingSeatRepository.saveAll(seats);

        if (previousStatus == BookingStatus.LOCKED) {
            try {
                seatLockClient.releaseSeats(booking.getShowId(), new SeatLockClient.ReleaseSeatsRequest(bookingId, seatIds));
            } catch (Exception e) {
                log.warn("Best-effort lock release failed for bookingId={}", bookingId, e);
            }
        } else if (previousStatus == BookingStatus.CONFIRMED) {
            enqueueOutbox(
                    bookingId,
                    EventTopics.PAYMENT_REFUND_REQUESTED,
                    bookingId.toString(),
                    EventTypes.PAYMENT_REFUND_REQUESTED,
                    EventEnvelope.of(
                            EventTypes.PAYMENT_REFUND_REQUESTED,
                            correlationId,
                            bookingId,
                            userId,
                            new PaymentRefundRequestedPayload(null, booking.getTotalAmount(), "Booking cancelled by user")
                    )
            );
        }

        enqueueBookingEvent(booking, seatIds, EventTypes.BOOKING_CANCELLED, "Cancelled by user", correlationId);
        return toResponse(booking, seats);
    }

    @Transactional
    public void handleLockConfirmed(UUID bookingId, Instant lockExpiresAt) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            if (!stateMachine.canTransition(booking.getStatus(), BookingStatus.LOCKED)) {
                return;
            }
            booking.setStatus(BookingStatus.LOCKED);
            booking.setLockExpiresAt(lockExpiresAt);
            booking.setUpdatedAt(Instant.now());
            bookingRepository.save(booking);
            log.info("Booking {} transitioned to LOCKED until {}", bookingId, lockExpiresAt);
        });
    }

    @Transactional
    public void handleLockFailed(UUID bookingId, String reason, String correlationId) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            if (!stateMachine.canTransition(booking.getStatus(), BookingStatus.FAILED)) {
                return;
            }
            booking.setStatus(BookingStatus.FAILED);
            booking.setUpdatedAt(Instant.now());
            bookingRepository.save(booking);

            List<BookingSeatEntity> seats = bookingSeatRepository.findByBookingId(bookingId);
            seats.forEach(s -> s.setStatus("FAILED"));
            bookingSeatRepository.saveAll(seats);

            List<String> seatIds = seats.stream().map(BookingSeatEntity::getSeatId).toList();
            enqueueBookingEvent(booking, seatIds, EventTypes.BOOKING_FAILED, reason, correlationId);
        });
    }

    @Transactional
    public void handleLockExpired(UUID bookingId, String correlationId) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            if (!stateMachine.canTransition(booking.getStatus(), BookingStatus.EXPIRED)) {
                return;
            }
            booking.setStatus(BookingStatus.EXPIRED);
            booking.setUpdatedAt(Instant.now());
            bookingRepository.save(booking);

            List<BookingSeatEntity> seats = bookingSeatRepository.findByBookingId(bookingId);
            seats.forEach(s -> s.setStatus("EXPIRED"));
            bookingSeatRepository.saveAll(seats);

            List<String> seatIds = seats.stream().map(BookingSeatEntity::getSeatId).toList();
            enqueueBookingEvent(booking, seatIds, EventTypes.BOOKING_EXPIRED, "Seat lock expired", correlationId);
        });
    }

    @Transactional
    public void handlePaymentSucceeded(UUID bookingId, UUID paymentId, BigDecimal amount, String correlationId) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            if (booking.getStatus() == BookingStatus.EXPIRED
                    || (booking.getLockExpiresAt() != null && booking.getLockExpiresAt().isBefore(Instant.now()))) {
                if (booking.getStatus() == BookingStatus.LOCKED) {
                    booking.setStatus(BookingStatus.EXPIRED);
                    booking.setUpdatedAt(Instant.now());
                    bookingRepository.save(booking);
                }
                enqueueOutbox(
                        bookingId,
                        EventTopics.PAYMENT_REFUND_REQUESTED,
                        bookingId.toString(),
                        EventTypes.PAYMENT_REFUND_REQUESTED,
                        EventEnvelope.of(
                                EventTypes.PAYMENT_REFUND_REQUESTED,
                                correlationId,
                                bookingId,
                                booking.getUserId(),
                                new PaymentRefundRequestedPayload(paymentId, amount, "Late payment after lock expiry")
                        )
                );
                log.warn("Late payment for expired bookingId={}, refund requested", bookingId);
                return;
            }

            if (!stateMachine.canTransition(booking.getStatus(), BookingStatus.CONFIRMED)) {
                return;
            }

            List<BookingSeatEntity> seats = bookingSeatRepository.findByBookingId(bookingId);
            try {
                booking.setStatus(BookingStatus.CONFIRMED);
                booking.setUpdatedAt(Instant.now());
                bookingRepository.save(booking);

                seats.forEach(s -> s.setStatus("CONFIRMED"));
                bookingSeatRepository.saveAll(seats);
                bookingSeatRepository.flush();

                List<String> seatIds = seats.stream().map(BookingSeatEntity::getSeatId).toList();
                enqueueBookingEvent(booking, seatIds, EventTypes.BOOKING_CONFIRMED, "Booking confirmed", correlationId);
                log.info("Booking {} CONFIRMED", bookingId);
            } catch (DataIntegrityViolationException ex) {
                log.error("DB unique constraint prevented double booking for bookingId={}", bookingId, ex);
                throw ex;
            }
        });
    }

    @Transactional(readOnly = true)
    public List<String> getConfirmedSeats(UUID showId) {
        return bookingSeatRepository.findByShowIdAndStatus(showId, "CONFIRMED").stream()
                .map(BookingSeatEntity::getSeatId)
                .toList();
    }

    private BookingEntity findOwnedBooking(UUID userId, UUID bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return booking;
    }

    private void enqueueBookingEvent(BookingEntity booking, List<String> seatIds, String eventType, String reason, String correlationId) {
        BookingEventPayload payload = new BookingEventPayload(
                booking.getBookingRef(),
                booking.getShowId(),
                seatIds,
                booking.getTotalAmount(),
                booking.getStatus().name(),
                null,
                null,
                reason
        );
        enqueueOutbox(
                booking.getId(),
                EventTopics.BOOKING_EVENTS,
                booking.getId().toString(),
                eventType,
                EventEnvelope.of(eventType, correlationId, booking.getId(), booking.getUserId(), payload)
        );
    }

    private void enqueueOutbox(UUID aggregateId, String topic, String partitionKey, String eventType, Object envelope) {
        try {
            String json = objectMapper.writeValueAsString(envelope);
            outboxEventRepository.save(new OutboxEventEntity(
                    UUID.randomUUID(),
                    aggregateId,
                    topic,
                    partitionKey,
                    eventType,
                    json,
                    Instant.now()
            ));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox event", e);
        }
    }

    private BookingResponse toResponse(BookingEntity booking) {
        return toResponse(booking, bookingSeatRepository.findByBookingId(booking.getId()));
    }

    private BookingResponse toResponse(BookingEntity booking, List<BookingSeatEntity> seats) {
        List<BookingSeatResponse> seatDtos = seats.stream()
                .map(s -> new BookingSeatResponse(s.getSeatId(), s.getPrice(), s.getStatus()))
                .toList();
        return new BookingResponse(
                booking.getId(),
                booking.getBookingRef(),
                booking.getUserId(),
                booking.getShowId(),
                booking.getStatus(),
                booking.getTotalAmount(),
                booking.getLockExpiresAt(),
                booking.getCreatedAt(),
                seatDtos
        );
    }
}
