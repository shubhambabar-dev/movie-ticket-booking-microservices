package com.movieticket.booking.repository;

import com.movieticket.booking.entity.BookingSeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingSeatRepository extends JpaRepository<BookingSeatEntity, UUID> {
    List<BookingSeatEntity> findByBookingId(UUID bookingId);
    boolean existsByShowIdAndSeatIdInAndStatus(UUID showId, List<String> seatIds, String status);
    List<BookingSeatEntity> findByShowIdAndStatus(UUID showId, String status);
}
