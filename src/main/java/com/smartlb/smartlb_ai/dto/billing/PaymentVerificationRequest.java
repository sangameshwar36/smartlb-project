package com.smartlb.smartlb_ai.dto.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PaymentVerificationRequest(
    @NotNull(message = "Invoice ID is required")
    Long invoiceId,

    @NotBlank(message = "Order ID is required")
    String orderId,

    @NotBlank(message = "Payment ID is required")
    String paymentId,

    String signature
) {}

