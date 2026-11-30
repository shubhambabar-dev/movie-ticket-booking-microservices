package com.movieticket.booking.service;

import com.movieticket.booking.domain.BookingStatus;
import com.movieticket.booking.entity.BookingEntity;
import com.movieticket.booking.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class BookingSafetyNetJob {

    private static final Logger log = LoggerFactory.getLogger(BookingSafetyNetJob.class);

    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private final long pendingLockTimeoutSeconds;

    public BookingSafetyNetJob(
            BookingRepository bookingRepository,
            BookingService bookingService,
            @Value("${app.booking.pending-lock-timeout-seconds:60}") long pendingLockTimeoutSeconds
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingService = bookingService;
        this.pendingLockTimeoutSeconds = pendingLockTimeoutSeconds;
    }

    @Scheduled(fixedDelay = 15000)
    public void expireStaleBookings() {
        Instant now = Instant.now();
        List<BookingEntity> expiredLocks = bookingRepository.findByStatusAndLockExpiresAtBefore(BookingStatus.LOCKED, now);
        for (BookingEntity booking : expiredLocks) {
            log.warn("Safety-net expiring stale LOCKED bookingId={}", booking.getId());
            bookingService.handleLockExpired(booking.getId(), UUID.randomUUID().toString());
        }

        Instant pendingCutoff = now.minusSeconds(pendingLockTimeoutSeconds);
        List<BookingEntity> stuckPending = bookingRepository.findByStatusAndCreatedAtBefore(BookingStatus.PENDING_LOCK, pendingCutoff);
        for (BookingEntity booking : stuckPending) {
            log.warn("Safety-net failing stuck PENDING_LOCK bookingId={}", booking.getId());
            bookingService.handleLockFailed(booking.getId(), "Seat lock service timeout", UUID.randomUUID().toString());
        }
    }
}
