package com.smartlb.smartlb_ai.service.billing.payment;

import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.enums.PaymentProviderType;
import com.smartlb.smartlb_ai.enums.PaymentStatus;

import java.math.BigDecimal;

public interface PaymentGatewayProvider {

    PaymentProviderType getProviderType();

    PaymentOrderResult createOrder(Long tenantId, Invoice invoice, String idempotencyKey);

    PaymentVerificationResult verifyPayment(Invoice invoice, String orderId, String paymentId, String signature);

    WebhookResult handleWebhook(String payload, String signatureHeader);

    record PaymentOrderResult(
        String orderId,
        String clientSecret,
        BigDecimal amount,
        String currency
    ) {}

    record PaymentVerificationResult(
        boolean success,
        String transactionId,
        String message,
        PaymentStatus status
    ) {}

    record WebhookResult(
        boolean handled,
        String eventType,
        String externalTransactionId,
        Long invoiceId,
        PaymentStatus status
    ) {}
}

