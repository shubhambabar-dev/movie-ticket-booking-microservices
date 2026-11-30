package com.movieticket.events.payload;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentSucceededPayload(
        UUID paymentId,
        BigDecimal amount,
        String providerRef
) {
}
