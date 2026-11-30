package com.movieticket.booking.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@FeignClient(name = "catalog-service", url = "${app.clients.catalog-url:http://localhost:8082}")
public interface CatalogClient {

    record SeatDto(String seatId, String rowLabel, int seatNumber, String seatType, BigDecimal price) {}

    record ShowDetailDto(
            UUID id,
            UUID movieId,
            UUID screenId,
            Instant startTime,
            Instant endTime,
            Map<String, BigDecimal> pricesBySeatType,
            List<SeatDto> seats
    ) {}

    @GetMapping("/shows/{id}")
    ShowDetailDto getShowDetail(@PathVariable("id") UUID id);
}
