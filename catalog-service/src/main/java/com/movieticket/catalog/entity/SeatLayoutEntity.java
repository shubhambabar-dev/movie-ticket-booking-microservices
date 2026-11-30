package com.movieticket.catalog.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "seat_layouts")
public class SeatLayoutEntity {
    @Id
    private UUID id;
    @Column(name = "screen_id", nullable = false)
    private UUID screenId;
    @Column(name = "seat_id", nullable = false)
    private String seatId;
    @Column(name = "row_label", nullable = false)
    private String rowLabel;
    @Column(name = "seat_number", nullable = false)
    private int seatNumber;
    @Column(name = "seat_type", nullable = false)
    private String seatType;

    public UUID getId() { return id; }
    public UUID getScreenId() { return screenId; }
    public String getSeatId() { return seatId; }
    public String getRowLabel() { return rowLabel; }
    public int getSeatNumber() { return seatNumber; }
    public String getSeatType() { return seatType; }
}
