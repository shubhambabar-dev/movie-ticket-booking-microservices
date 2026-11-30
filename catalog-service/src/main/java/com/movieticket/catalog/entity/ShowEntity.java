package com.movieticket.catalog.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shows")
public class ShowEntity {
    @Id
    private UUID id;
    @Column(name = "movie_id", nullable = false)
    private UUID movieId;
    @Column(name = "screen_id", nullable = false)
    private UUID screenId;
    @Column(name = "start_time", nullable = false)
    private Instant startTime;
    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    public UUID getId() { return id; }
    public UUID getMovieId() { return movieId; }
    public UUID getScreenId() { return screenId; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
}
