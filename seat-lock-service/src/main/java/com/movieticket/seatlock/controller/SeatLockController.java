package com.movieticket.seatlock.controller;

import com.movieticket.seatlock.service.SeatLockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Seat Locks", description = "Inspect live Redis seat locks and release locks by owner")
public class SeatLockController {

    private final SeatLockService seatLockService;

    public SeatLockController(SeatLockService seatLockService) {
        this.seatLockService = seatLockService;
    }

    @Schema(description = "Currently locked seat IDs for a show")
    public record SeatStatusResponse(UUID showId, List<String> lockedSeatIds) {}

    @Schema(description = "Request to release seats for a specific booking")
    public record ReleaseSeatsRequest(
            @Schema(description = "Booking UUID that owns the lock", required = true) UUID bookingId,
            @Schema(description = "Seat IDs to release", required = true) List<String> seatIds
    ) {}

    @Operation(summary = "Get locked seat IDs for a show",
               description = "Scans Redis for all lock:{showId}:{seatId} keys and returns the locked seat IDs. " +
                              "Used by the catalog-service seat map and by the UI.")
    @ApiResponse(responseCode = "200", description = "Locked seat list returned",
                 content = @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = SeatStatusResponse.class)))
    @GetMapping("/shows/{showId}/seat-status")
    public SeatStatusResponse getSeatStatus(
            @Parameter(description = "Show UUID", required = true) @PathVariable UUID showId) {
        return new SeatStatusResponse(showId, seatLockService.getLockedSeats(showId));
    }

    @Operation(summary = "Release seat locks (owner only)",
               description = "Owner-verified lock release using a Redis Lua compare-and-delete. " +
                              "Only the booking that created the lock (matching bookingId:userId) can release it. " +
                              "Returns the number of seats actually released.",
               security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Number of seats released",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(type = "integer", example = "2"))),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT", content = @Content)
    })
    @PostMapping("/shows/{showId}/locks/release")
    public long releaseSeats(
            @Parameter(description = "Show UUID", required = true) @PathVariable UUID showId,
            @RequestBody ReleaseSeatsRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return seatLockService.releaseSeats(showId, request.seatIds(), request.bookingId(), userId);
    }
}
