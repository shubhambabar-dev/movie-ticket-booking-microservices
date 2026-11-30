package com.movieticket.catalog.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "movies")
public class MovieEntity {
    @Id
    private UUID id;
    @Column(nullable = false)
    private String title;
    @Column(nullable = false)
    private String genre;
    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;
    @Column(nullable = false)
    private String language;
    @Column(nullable = false)
    private String rating;

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getGenre() { return genre; }
    public int getDurationMinutes() { return durationMinutes; }
    public String getLanguage() { return language; }
    public String getRating() { return rating; }
}
