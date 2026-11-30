package com.movieticket.catalog.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "ticket_prices")
public class TicketPriceEntity {
    @Id
    private UUID id;
    @Column(name = "show_id", nullable = false)
    private UUID showId;
    @Column(name = "seat_type", nullable = false)
    private String seatType;
    @Column(nullable = false)
    private BigDecimal price;

    public UUID getId() { return id; }
    public UUID getShowId() { return showId; }
    public String getSeatType() { return seatType; }
    public BigDecimal getPrice() { return price; }
}
