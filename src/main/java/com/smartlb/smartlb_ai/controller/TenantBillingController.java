package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.billing.*;
import com.smartlb.smartlb_ai.entity.Invoice;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.billing.InvoiceService;
import com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService;
import com.smartlb.smartlb_ai.service.billing.UsageMeteringService;
import com.smartlb.smartlb_ai.service.billing.payment.PaymentGatewayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/billing")
@RequiredArgsConstructor
public class TenantBillingController {

    private final UsageMeteringService usageMeteringService;
    private final QuotaEnforcementService quotaEnforcementService;
    private final InvoiceService invoiceService;
    private final PaymentGatewayService paymentGatewayService;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/usage")
    public ResponseEntity<UsageSummaryResponse> getCurrentUsage(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(usageMeteringService.getCurrentUsage(tenantId));
    }

    @GetMapping("/quotas")
    public ResponseEntity<QuotaStatusResponse> getQuotaStatus(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(quotaEnforcementService.getQuotaStatus(tenantId));
    }

    @GetMapping("/invoices")
    public ResponseEntity<PageResponse<InvoiceResponse>> getInvoices(
        @PathVariable Long tenantId,
        @PageableDefault(size = 20, sort = "issuedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(invoiceService.getTenantInvoices(tenantId, pageable));
    }

    @GetMapping("/invoices/{invoiceId}")
    public ResponseEntity<InvoiceResponse> getInvoiceById(
        @PathVariable Long tenantId,
        @PathVariable Long invoiceId
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(invoiceService.getInvoiceById(tenantId, invoiceId));
    }

    @GetMapping("/invoices/{invoiceId}/download")
    public ResponseEntity<String> downloadInvoice(
        @PathVariable Long tenantId,
        @PathVariable Long invoiceId
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        String html = invoiceService.generateInvoiceHtml(tenantId, invoiceId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"invoice-" + invoiceId + ".html\"")
            .contentType(MediaType.TEXT_HTML)
            .body(html);
    }

    @PostMapping("/generate-invoice")
    public ResponseEntity<InvoiceResponse> generateInvoice(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        Invoice invoice = invoiceService.generatePeriodInvoice(tenantId);
        return ResponseEntity.ok(invoiceService.toResponse(invoice));
    }

    @PostMapping("/pay")
    public ResponseEntity<PaymentOrderResponse> createPaymentOrder(
        @PathVariable Long tenantId,
        @Valid @RequestBody PaymentOrderRequest request
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(paymentGatewayService.createPaymentOrder(tenantId, request));
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentVerificationResponse> verifyPayment(
        @PathVariable Long tenantId,
        @Valid @RequestBody PaymentVerificationRequest request
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(paymentGatewayService.verifyPayment(tenantId, request));
    }
}

