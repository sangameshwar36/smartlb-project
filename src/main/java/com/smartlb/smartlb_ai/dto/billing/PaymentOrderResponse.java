package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.PaymentProviderType;

import java.math.BigDecimal;

public record PaymentOrderResponse(
    String idempotencyKey,
    Long invoiceId,
    String invoiceNumber,
    BigDecimal amount,
    String currency,
    PaymentProviderType providerType,
    String orderId,
    String clientSecret
) {}

