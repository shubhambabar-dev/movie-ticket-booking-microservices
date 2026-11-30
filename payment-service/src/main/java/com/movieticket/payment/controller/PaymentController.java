package com.movieticket.payment.controller;

import com.movieticket.payment.service.PaymentService;
import com.movieticket.payment.service.PaymentService.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Tag(name = "Payments", description = "Mock payment processing. Idempotent per bookingId. " +
        "Publishes payment-succeeded / payment-failed Kafka events.")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(summary = "Create / initiate a payment",
               description = "Processes a mock payment for a booking. Idempotent — same bookingId returns the " +
                              "existing payment. Set simulateFailure=true to test the failure path. " +
                              "On success publishes payment-succeeded; on failure publishes payment-failed.",
               security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Payment processed",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = PaymentResponse.class))),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT", content = @Content),
        @ApiResponse(responseCode = "403", description = "Payment belongs to a different user", content = @Content)
    })
    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse createPayment(
            @Parameter(description = "Trace correlation ID") @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @RequestBody CreatePaymentRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        String corrId = correlationId != null ? correlationId : UUID.randomUUID().toString();
        return paymentService.processPayment(userId, request, corrId);
    }

    @Operation(summary = "Payment gateway webhook callback",
               description = "Receives async payment result from the (mock) payment provider. " +
                              "Requires X-Payment-Signature header matching the configured HMAC secret. " +
                              "Publishes payment-succeeded or payment-failed and updates payment status.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Callback processed",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = PaymentResponse.class))),
        @ApiResponse(responseCode = "401", description = "Invalid or missing HMAC signature", content = @Content),
        @ApiResponse(responseCode = "404", description = "Payment not found for bookingId", content = @Content)
    })
    @PostMapping("/payments/callback")
    public PaymentResponse paymentCallback(
            @Parameter(description = "HMAC signature validating the callback origin", required = true)
            @RequestHeader(value = "X-Payment-Signature", required = false) String signature,
            @Parameter(description = "Trace correlation ID") @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @RequestBody PaymentCallbackRequest request
    ) {
        String corrId = correlationId != null ? correlationId : UUID.randomUUID().toString();
        return paymentService.handleCallback(signature, request, corrId);
    }
}
