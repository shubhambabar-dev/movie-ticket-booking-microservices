package com.movieticket.booking.controller;

import com.movieticket.booking.dto.BookingDtos.*;
import com.movieticket.booking.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Bookings", description = "Create, poll, cancel, and list bookings. " +
        "Async seat-lock flow: POST returns 202 Accepted — poll GET /{id} until status = LOCKED, then pay.")
@SecurityRequirement(name = "bearerAuth")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Operation(summary = "Create a booking (async seat lock)",
               description = "Initiates a booking for the given show and seat IDs. The seat-lock is requested " +
                              "asynchronously via Kafka; the booking starts in state PENDING_LOCK. " +
                              "Poll GET /bookings/{id} until status is LOCKED (or FAILED). " +
                              "Requires a client-generated Idempotency-Key header — same key returns the same booking.")
    @ApiResponses({
        @ApiResponse(responseCode = "202", description = "Booking accepted, seat lock in progress",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = BookingResponse.class))),
        @ApiResponse(responseCode = "400", description = "Validation error or show has already started",
                     content = @Content),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT", content = @Content),
        @ApiResponse(responseCode = "409", description = "One or more seats already CONFIRMED", content = @Content)
    })
    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BookingResponse createBooking(
            @Parameter(description = "Client-generated UUID to deduplicate concurrent booking attempts",
                       required = true, example = "550e8400-e29b-41d4-a716-446655440000")
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Parameter(description = "Trace correlation ID propagated through all services")
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @Valid @RequestBody CreateBookingRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        String corrId = correlationId != null ? correlationId : UUID.randomUUID().toString();
        return bookingService.createBooking(userId, idempotencyKey, request, corrId);
    }

    @Operation(summary = "Get booking by ID",
               description = "Returns the booking owned by the authenticated user. " +
                              "Returns 403 if the booking belongs to another user.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Booking returned",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = BookingResponse.class))),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT", content = @Content),
        @ApiResponse(responseCode = "403", description = "Booking belongs to another user", content = @Content),
        @ApiResponse(responseCode = "404", description = "Booking not found", content = @Content)
    })
    @GetMapping("/bookings/{id}")
    public BookingResponse getBooking(
            @Parameter(description = "Booking UUID", required = true) @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return bookingService.getBooking(userId, id);
    }

    @Operation(summary = "List current user's bookings",
               description = "Returns all bookings for the authenticated user ordered by creation time descending.")
    @ApiResponse(responseCode = "200", description = "Booking list returned",
                 content = @Content(mediaType = "application/json",
                                    array = @ArraySchema(schema = @Schema(implementation = BookingResponse.class))))
    @GetMapping("/bookings")
    public List<BookingResponse> getUserBookings(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return bookingService.getUserBookings(userId);
    }

    @Operation(summary = "Cancel a booking",
               description = "Transitions a LOCKED booking to CANCELLED (releases Redis lock) or a CONFIRMED " +
                              "booking to CANCELLED (emits payment-refund-requested). " +
                              "Only the booking owner can cancel.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Booking cancelled",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = BookingResponse.class))),
        @ApiResponse(responseCode = "400", description = "Invalid state transition (e.g. already EXPIRED)",
                     content = @Content),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT", content = @Content),
        @ApiResponse(responseCode = "403", description = "Not the booking owner", content = @Content),
        @ApiResponse(responseCode = "404", description = "Booking not found", content = @Content)
    })
    @PostMapping("/bookings/{id}/cancel")
    public BookingResponse cancelBooking(
            @Parameter(description = "Booking UUID", required = true) @PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        String corrId = correlationId != null ? correlationId : UUID.randomUUID().toString();
        return bookingService.cancelBooking(userId, id, corrId);
    }

    @Operation(summary = "Get confirmed seat IDs for a show (internal)",
               description = "Returns the list of seat IDs with status CONFIRMED for a show. " +
                              "Used by catalog-service to build the combined seat map. No auth required.")
    @ApiResponse(responseCode = "200", description = "Confirmed seat list returned",
                 content = @Content(mediaType = "application/json",
                                    array = @ArraySchema(schema = @Schema(type = "string", example = "A1"))))
    @GetMapping("/shows/{showId}/booked-seats")
    public List<String> getConfirmedSeats(
            @Parameter(description = "Show UUID", required = true) @PathVariable UUID showId) {
        return bookingService.getConfirmedSeats(showId);
    }
}
