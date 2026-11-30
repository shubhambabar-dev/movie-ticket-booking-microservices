package com.movieticket.catalog.controller;

import com.movieticket.catalog.dto.CatalogDtos.SeatDto;
import com.movieticket.catalog.dto.CatalogDtos.ShowDetailDto;
import com.movieticket.catalog.service.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.*;

@RestController
@Tag(name = "Seat Map", description = "Combined real-time seat availability for a show (AVAILABLE / LOCKED / BOOKED)")
public class SeatMapController {

    private static final Logger log = LoggerFactory.getLogger(SeatMapController.class);

    private final CatalogService catalogService;
    private final RestClient restClient;
    private final String seatLockUrl;
    private final String bookingUrl;

    public SeatMapController(
            CatalogService catalogService,
            @Value("${app.clients.seat-lock-url:http://localhost:8083}") String seatLockUrl,
            @Value("${app.clients.booking-url:http://localhost:8084}") String bookingUrl
    ) {
        this.catalogService = catalogService;
        this.restClient = RestClient.create();
        this.seatLockUrl = seatLockUrl;
        this.bookingUrl = bookingUrl;
    }

    public record SeatStatusResponse(UUID showId, List<String> lockedSeatIds) {}

    @Schema(description = "Seat with live availability status")
    public record SeatAvailabilityDto(
            @Schema(description = "Seat identifier, e.g. 'A1'", example = "A1") String seatId,
            @Schema(description = "Row label", example = "A") String rowLabel,
            @Schema(description = "Seat number within the row", example = "1") int seatNumber,
            @Schema(description = "Seat category", example = "REGULAR", allowableValues = {"REGULAR", "VIP"}) String seatType,
            @Schema(description = "Ticket price for this seat", example = "250.00") BigDecimal price,
            @Schema(description = "Live availability status", example = "AVAILABLE",
                    allowableValues = {"AVAILABLE", "LOCKED", "BOOKED"}) String availability
    ) {}

    @Operation(summary = "Get seat availability map for a show",
               description = "Combines the catalog seat layout with live Redis lock data (seat-lock-service) and " +
                              "confirmed bookings (booking-service) to return a per-seat status: " +
                              "AVAILABLE, LOCKED (5-min TTL hold), or BOOKED (confirmed).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Seat map returned",
                     content = @Content(mediaType = "application/json",
                                        array = @ArraySchema(schema = @Schema(implementation = SeatAvailabilityDto.class)))),
        @ApiResponse(responseCode = "404", description = "Show not found", content = @Content)
    })
    @GetMapping("/shows/{id}/seats")
    public List<SeatAvailabilityDto> getSeatMap(
            @Parameter(description = "Show UUID", required = true) @PathVariable UUID id) {
        ShowDetailDto show = catalogService.getShowDetail(id);
        Set<String> locked = fetchLockedSeats(id);
        Set<String> booked = fetchBookedSeats(id);

        return show.seats().stream()
                .map((SeatDto seat) -> {
                    String status = booked.contains(seat.seatId()) ? "BOOKED"
                            : locked.contains(seat.seatId()) ? "LOCKED"
                            : "AVAILABLE";
                    return new SeatAvailabilityDto(
                            seat.seatId(), seat.rowLabel(), seat.seatNumber(),
                            seat.seatType(), seat.price(), status);
                })
                .toList();
    }

    private Set<String> fetchLockedSeats(UUID showId) {
        try {
            SeatStatusResponse res = restClient.get()
                    .uri(seatLockUrl + "/shows/{id}/seat-status", showId)
                    .retrieve()
                    .body(SeatStatusResponse.class);
            return res != null && res.lockedSeatIds() != null ? new HashSet<>(res.lockedSeatIds()) : Set.of();
        } catch (Exception e) {
            log.warn("Could not fetch locked seats for showId={}: {}", showId, e.getMessage());
            return Set.of();
        }
    }

    private Set<String> fetchBookedSeats(UUID showId) {
        try {
            List<String> res = restClient.get()
                    .uri(bookingUrl + "/shows/{id}/booked-seats", showId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return res != null ? new HashSet<>(res) : Set.of();
        } catch (Exception e) {
            log.warn("Could not fetch booked seats for showId={}: {}", showId, e.getMessage());
            return Set.of();
        }
    }
}
