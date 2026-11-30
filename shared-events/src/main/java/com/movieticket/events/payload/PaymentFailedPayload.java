package com.movieticket.events.payload;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentFailedPayload(
        UUID paymentId,
        BigDecimal amount,
        String reason
) {
}
