package com.movieticket.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record MovieDto(
            UUID id,
            String title,
            String genre,
            int durationMinutes,
            String language,
            String rating
    ) {}

    public record ShowSummaryDto(
            UUID id,
            UUID movieId,
            UUID screenId,
            Instant startTime,
            Instant endTime
    ) {}

    public record SeatDto(
            String seatId,
            String rowLabel,
            int seatNumber,
            String seatType,
            BigDecimal price
    ) {}

    public record ShowDetailDto(
            UUID id,
            UUID movieId,
            UUID screenId,
            Instant startTime,
            Instant endTime,
            Map<String, BigDecimal> pricesBySeatType,
            List<SeatDto> seats
    ) {}
}
