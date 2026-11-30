package com.movieticket.booking.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "booking_seats")
public class BookingSeatEntity {

    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Column(name = "seat_id", nullable = false)
    private String seatId;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private String status;

    public BookingSeatEntity() {
    }

    public BookingSeatEntity(UUID id, UUID bookingId, UUID showId, String seatId, BigDecimal price, String status) {
        this.id = id;
        this.bookingId = bookingId;
        this.showId = showId;
        this.seatId = seatId;
        this.price = price;
        this.status = status;
    }

    public UUID getId() { return id; }
    public UUID getBookingId() { return bookingId; }
    public UUID getShowId() { return showId; }
    public String getSeatId() { return seatId; }
    public BigDecimal getPrice() { return price; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
