package com.movieticket.events.payload;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRefundRequestedPayload(
        UUID paymentId,
        BigDecimal amount,
        String reason
) {
}
