package com.smartlb.smartlb_ai.service.billing;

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
import com.smartlb.smartlb_ai.repository.InvoiceRepository;
import com.smartlb.smartlb_ai.repository.PaymentTransactionRepository;
import com.smartlb.smartlb_ai.service.billing.payment.MockPaymentGatewayProvider;
import com.smartlb.smartlb_ai.service.billing.payment.PaymentGatewayService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentGatewayService Unit Tests")
class PaymentGatewayServiceTest {

    @Mock private PaymentTransactionRepository paymentRepository;
    @Mock private InvoiceRepository invoiceRepository;

    private PaymentGatewayService paymentService;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        SmartLbProperties properties = new SmartLbProperties();
        properties.getBilling().setPaymentProvider("MOCK");
        MockPaymentGatewayProvider mockProvider = new MockPaymentGatewayProvider();

        paymentService = new PaymentGatewayService(
            List.of(mockProvider),
            paymentRepository,
            invoiceRepository,
            properties
        );

        invoice = Invoice.builder()
            .id(1L)
            .invoiceNumber("INV-202611-0001")
            .tenantId(10L)
            .subscriptionId(100L)
            .planKey("starter")
            .totalAmount(new BigDecimal("29.00"))
            .currency("USD")
            .status(InvoiceStatus.ISSUED)
            .build();
    }

    @Test
    @DisplayName("Creates payment order with idempotency key")
    void testCreatePaymentOrder() {
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.save(any(PaymentTransaction.class))).thenAnswer(i -> i.getArgument(0));

        PaymentOrderResponse response = paymentService.createPaymentOrder(10L, new PaymentOrderRequest(1L));

        assertThat(response).isNotNull();
        assertThat(response.invoiceNumber()).isEqualTo("INV-202611-0001");
        assertThat(response.amount()).isEqualByComparingTo("29.00");
        assertThat(response.providerType()).isEqualTo(PaymentProviderType.MOCK);
        verify(paymentRepository).save(any(PaymentTransaction.class));
    }

    @Test
    @DisplayName("Throws ConflictException when attempting to pay an already paid invoice")
    void testCreatePaymentOrderAlreadyPaid() {
        invoice.setStatus(InvoiceStatus.PAID);
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> paymentService.createPaymentOrder(10L, new PaymentOrderRequest(1L)))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("already paid");
    }

    @Test
    @DisplayName("Verifies successful payment and marks invoice PAID")
    void testVerifyPaymentSuccess() {
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.findByProviderTransactionId("order_123")).thenReturn(Optional.of(
            PaymentTransaction.builder().id(5L).tenantId(10L).invoiceId(1L).status(PaymentStatus.PENDING).build()
        ));

        PaymentVerificationResponse res = paymentService.verifyPayment(10L, new PaymentVerificationRequest(
            1L, "order_123", "pay_sim_999", "sig"
        ));

        assertThat(res.verified()).isTrue();
        assertThat(res.paymentStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getPaidAt()).isNotNull();
        verify(invoiceRepository).save(invoice);
    }
}
