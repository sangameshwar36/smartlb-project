package com.smartlb.smartlb_ai.dto.billing;

import java.math.BigDecimal;

public record InvoiceLineItemResponse(
    Long id,
    String description,
    long quantity,
    BigDecimal unitPrice,
    BigDecimal totalPrice
) {}

