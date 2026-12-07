package com.smartlb.smartlb_ai.dto.billing;

import jakarta.validation.constraints.NotNull;

public record PaymentOrderRequest(
    @NotNull(message = "Invoice ID is required")
    Long invoiceId
) {}

