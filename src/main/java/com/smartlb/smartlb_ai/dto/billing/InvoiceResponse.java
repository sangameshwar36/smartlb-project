package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.InvoiceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record InvoiceResponse(
    Long id,
    String invoiceNumber,
    Long tenantId,
    Long subscriptionId,
    String planKey,
    Instant billingPeriodStart,
    Instant billingPeriodEnd,
    BigDecimal basePlanFee,
    BigDecimal overageFee,
    BigDecimal discountAmount,
    BigDecimal taxAmount,
    BigDecimal totalAmount,
    String currency,
    InvoiceStatus status,
    Instant issuedAt,
    Instant dueDate,
    Instant paidAt,
    List<InvoiceLineItemResponse> lineItems
) {}

