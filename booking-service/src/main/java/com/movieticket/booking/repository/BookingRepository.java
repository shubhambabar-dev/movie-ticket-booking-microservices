package com.movieticket.booking.repository;

import com.movieticket.booking.domain.BookingStatus;
import com.movieticket.booking.entity.BookingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<BookingEntity, UUID> {
    Optional<BookingEntity> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);
    List<BookingEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<BookingEntity> findByStatusAndLockExpiresAtBefore(BookingStatus status, Instant cutoff);
    List<BookingEntity> findByStatusAndCreatedAtBefore(BookingStatus status, Instant cutoff);
}
