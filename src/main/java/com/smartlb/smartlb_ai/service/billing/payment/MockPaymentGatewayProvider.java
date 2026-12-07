package com.smartlb.smartlb_ai.service.billing.payment;

import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.enums.PaymentProviderType;
import com.smartlb.smartlb_ai.enums.PaymentStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
public class MockPaymentGatewayProvider implements PaymentGatewayProvider {

    @Override
    public PaymentProviderType getProviderType() {
        return PaymentProviderType.MOCK;
    }

    @Override
    public PaymentOrderResult createOrder(Long tenantId, Invoice invoice, String idempotencyKey) {
        String orderId = "mock_ord_" + UUID.randomUUID().toString().substring(0, 12);
        String clientSecret = "mock_secret_" + UUID.randomUUID().toString().substring(0, 16);

        log.info("MockPaymentGatewayProvider: Created mock order {} for invoice {} (amount={})",
            orderId, invoice.getInvoiceNumber(), invoice.getTotalAmount());

        return new PaymentOrderResult(
            orderId,
            clientSecret,
            invoice.getTotalAmount(),
            invoice.getCurrency()
        );
    }

    @Override
    public PaymentVerificationResult verifyPayment(Invoice invoice, String orderId, String paymentId, String signature) {
        log.info("MockPaymentGatewayProvider: Verifying mock payment {} for order {}", paymentId, orderId);

        // In mock mode, any non-blank paymentId succeeds
        if (paymentId == null || paymentId.isBlank() || paymentId.contains("fail")) {
            return new PaymentVerificationResult(
                false,
                paymentId,
                "Simulated payment decline or missing payment identifier",
                PaymentStatus.FAILED
            );
        }

        return new PaymentVerificationResult(
            true,
            paymentId != null ? paymentId : "mock_pay_" + UUID.randomUUID().toString().substring(0, 8),
            "Simulated payment verified successfully",
            PaymentStatus.COMPLETED
        );
    }

    @Override
    public WebhookResult handleWebhook(String payload, String signatureHeader) {
        log.info("MockPaymentGatewayProvider: Received mock webhook payload");
        return new WebhookResult(
            true,
            "payment_intent.succeeded",
            "mock_tx_" + UUID.randomUUID().toString().substring(0, 8),
            null,
            PaymentStatus.COMPLETED
        );
    }
}

