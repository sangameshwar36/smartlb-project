package com.smartlb.smartlb_ai.service.billing.payment;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.billing.PaymentOrderRequest;
import com.smartlb.smartlb_ai.dto.billing.PaymentOrderResponse;
import com.smartlb.smartlb_ai.dto.billing.PaymentVerificationRequest;
import com.smartlb.smartlb_ai.dto.billing.PaymentVerificationResponse;
import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.entity.PaymentTransaction;
import com.smartlb.smartlb_ai.enums.InvoiceStatus;
import com.smartlb.smartlb_ai.enums.PaymentProviderType;
import com.smartlb.smartlb_ai.enums.PaymentStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.InvoiceRepository;
import com.smartlb.smartlb_ai.repository.PaymentTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentGatewayService {

    private final List<PaymentGatewayProvider> providers;
    private final PaymentTransactionRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final SmartLbProperties properties;

    @Transactional
    public PaymentOrderResponse createPaymentOrder(Long tenantId, PaymentOrderRequest request) {
        Invoice invoice = invoiceRepository.findById(request.invoiceId())
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", request.invoiceId()));

        if (!invoice.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Invoice", "id", request.invoiceId());
        }

        if (invoice.getStatus() == InvoiceStatus.PAID) {
            throw new ConflictException("Invoice " + invoice.getInvoiceNumber() + " is already paid.");
        }

        PaymentProviderType providerType = resolveProviderType();
        PaymentGatewayProvider provider = getProvider(providerType);

        String idempotencyKey = String.format("pay_%d_%d_%s", tenantId, invoice.getId(), UUID.randomUUID().toString().substring(0, 8));

        PaymentGatewayProvider.PaymentOrderResult orderResult = provider.createOrder(tenantId, invoice, idempotencyKey);

        PaymentTransaction transaction = PaymentTransaction.builder()
            .idempotencyKey(idempotencyKey)
            .tenantId(tenantId)
            .invoiceId(invoice.getId())
            .providerType(providerType)
            .providerTransactionId(orderResult.orderId())
            .amount(invoice.getTotalAmount())
            .currency(invoice.getCurrency())
            .status(PaymentStatus.PENDING)
            .build();

        paymentRepository.save(transaction);

        return new PaymentOrderResponse(
            idempotencyKey,
            invoice.getId(),
            invoice.getInvoiceNumber(),
            invoice.getTotalAmount(),
            invoice.getCurrency(),
            providerType,
            orderResult.orderId(),
            orderResult.clientSecret()
        );
    }

    @Transactional
    public PaymentVerificationResponse verifyPayment(Long tenantId, PaymentVerificationRequest request) {
        Invoice invoice = invoiceRepository.findById(request.invoiceId())
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", request.invoiceId()));

        if (!invoice.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Invoice", "id", request.invoiceId());
        }

        if (invoice.getStatus() == InvoiceStatus.PAID) {
            return new PaymentVerificationResponse(true, "Invoice is already paid", PaymentStatus.COMPLETED, request.paymentId());
        }

        PaymentProviderType providerType = resolveProviderType();
        PaymentGatewayProvider provider = getProvider(providerType);

        PaymentGatewayProvider.PaymentVerificationResult result = provider.verifyPayment(
            invoice, request.orderId(), request.paymentId(), request.signature()
        );

        PaymentTransaction tx = paymentRepository.findByProviderTransactionId(request.orderId())
            .orElseGet(() -> paymentRepository.save(PaymentTransaction.builder()
                .idempotencyKey("ver_" + UUID.randomUUID().toString())
                .tenantId(tenantId)
                .invoiceId(invoice.getId())
                .providerType(providerType)
                .providerTransactionId(request.orderId())
                .amount(invoice.getTotalAmount())
                .currency(invoice.getCurrency())
                .status(PaymentStatus.PENDING)
                .build()));

        if (result.success()) {
            tx.setStatus(PaymentStatus.COMPLETED);
            tx.setProviderTransactionId(result.transactionId());
            paymentRepository.save(tx);

            invoice.setStatus(InvoiceStatus.PAID);
            invoice.setPaidAt(Instant.now());
            invoiceRepository.save(invoice);

            log.info("Invoice {} successfully marked PAID via provider {}", invoice.getInvoiceNumber(), providerType);
            return new PaymentVerificationResponse(true, "Payment verified successfully", PaymentStatus.COMPLETED, result.transactionId());
        } else {
            tx.setStatus(PaymentStatus.FAILED);
            tx.setFailureReason(result.message());
            paymentRepository.save(tx);

            log.warn("Payment verification failed for invoice {}: {}", invoice.getInvoiceNumber(), result.message());
            return new PaymentVerificationResponse(false, result.message(), PaymentStatus.FAILED, result.transactionId());
        }
    }

    @Transactional
    public PaymentGatewayProvider.WebhookResult processWebhook(String providerName, String payload, String signature) {
        PaymentProviderType type = PaymentProviderType.valueOf(providerName.toUpperCase());
        PaymentGatewayProvider provider = getProvider(type);
        return provider.handleWebhook(payload, signature);
    }

    private PaymentProviderType resolveProviderType() {
        String configured = properties.getBilling().getPaymentProvider();
        try {
            return PaymentProviderType.valueOf(configured.toUpperCase());
        } catch (Exception e) {
            return PaymentProviderType.MOCK;
        }
    }

    private PaymentGatewayProvider getProvider(PaymentProviderType type) {
        return providers.stream()
            .filter(p -> p.getProviderType() == type)
            .findFirst()
            .orElseGet(() -> providers.stream()
                .filter(p -> p.getProviderType() == PaymentProviderType.MOCK)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No payment gateway provider available")));
    }
}

