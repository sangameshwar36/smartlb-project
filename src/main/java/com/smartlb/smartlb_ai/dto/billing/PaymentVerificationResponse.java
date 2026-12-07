package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.PaymentStatus;

public record PaymentVerificationResponse(
    boolean verified,
    String message,
    PaymentStatus paymentStatus,
    String transactionId
) {}

