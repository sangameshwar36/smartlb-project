package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.billing.InvoiceLineItemResponse;
import com.smartlb.smartlb_ai.dto.billing.InvoiceResponse;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.InvoiceStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.InvoiceRepository;
import com.smartlb.smartlb_ai.repository.UsageAggregateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final UsageAggregateRepository usageRepository;
    private final SubscriptionLifecycleService lifecycleService;
    private final BillingCalculationService billingCalculationService;

    @Transactional
    public Invoice generatePeriodInvoice(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        SubscriptionPlan plan = sub.getPlan();

        Instant now = Instant.now();
        Instant periodStart = sub.getCurrentPeriodStart();
        Instant periodEnd = sub.getCurrentPeriodEnd();

        UsageAggregate usage = usageRepository.findCurrentByTenantIdAndTimestamp(tenantId, now)
            .orElse(null);

        BillingCalculationService.BillCalculationResult calc = billingCalculationService.calculatePeriodBill(
            plan, usage, BigDecimal.ZERO, BigDecimal.ZERO
        );

        String invoiceNumber = String.format("INV-%s-%s",
            DateTimeFormatter.ofPattern("yyyyMM").withZone(ZoneId.of("UTC")).format(now),
            UUID.randomUUID().toString().substring(0, 8).toUpperCase()
        );

        Invoice invoice = Invoice.builder()
            .invoiceNumber(invoiceNumber)
            .tenantId(tenantId)
            .subscriptionId(sub.getId())
            .planKey(plan.getPlanKey())
            .billingPeriodStart(periodStart)
            .billingPeriodEnd(periodEnd)
            .basePlanFee(calc.basePlanFee())
            .overageFee(calc.overageFee())
            .discountAmount(calc.discountAmount())
            .taxAmount(calc.taxAmount())
            .totalAmount(calc.totalAmount())
            .currency(plan.getCurrency())
            .status(calc.totalAmount().compareTo(BigDecimal.ZERO) == 0 ? InvoiceStatus.PAID : InvoiceStatus.ISSUED)
            .issuedAt(now)
            .dueDate(now.plus(15, ChronoUnit.DAYS))
            .paidAt(calc.totalAmount().compareTo(BigDecimal.ZERO) == 0 ? now : null)
            .lineItems(new ArrayList<>())
            .build();

        // Add Base Plan line item
        InvoiceLineItem baseItem = InvoiceLineItem.builder()
            .invoice(invoice)
            .description(String.format("SmartLB-AI %s Plan (Monthly Subscription)", plan.getName()))
            .quantity(1L)
            .unitPrice(calc.basePlanFee())
            .totalPrice(calc.basePlanFee())
            .build();
        invoice.getLineItems().add(baseItem);

        // Add Overage line item if applicable
        if (calc.overageRequests() > 0 && calc.overageFee().compareTo(BigDecimal.ZERO) > 0) {
            InvoiceLineItem overageItem = InvoiceLineItem.builder()
                .invoice(invoice)
                .description(String.format("Request Overage (%d requests above %d quota)", calc.overageRequests(), plan.getMonthlyRequestQuota()))
                .quantity((calc.overageRequests() + 999L) / 1000L)
                .unitPrice(plan.getOveragePricePerThousandRequests())
                .totalPrice(calc.overageFee())
                .build();
            invoice.getLineItems().add(overageItem);
        }

        Invoice saved = invoiceRepository.save(invoice);
        log.info("Generated invoice {} for tenant {}: total={}", invoiceNumber, tenantId, calc.totalAmount());
        return saved;
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> getTenantInvoices(Long tenantId, Pageable pageable) {
        Page<Invoice> page = invoiceRepository.findByTenantId(tenantId, pageable);
        List<InvoiceResponse> content = page.getContent().stream().map(this::toResponse).toList();
        return new PageResponse<>(
            content,
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages(),
            page.isLast()
        );
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceById(Long tenantId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", invoiceId));

        if (!invoice.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Invoice", "id", invoiceId);
        }

        return toResponse(invoice);
    }

    @Transactional(readOnly = true)
    public String generateInvoiceHtml(Long tenantId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", invoiceId));

        if (!invoice.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Invoice", "id", invoiceId);
        }

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Invoice ").append(invoice.getInvoiceNumber()).append("</title>")
            .append("<style>")
            .append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; margin: 40px; color: #1e293b; }")
            .append(".invoice-box { max-width: 800px; margin: auto; padding: 30px; border: 1px solid #e2e8f0; border-radius: 8px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.1); }")
            .append(".header { display: flex; justify-content: space-between; align-items: center; border-bottom: 2px solid #6366f1; padding-bottom: 20px; }")
            .append(".brand { font-size: 24px; font-weight: bold; color: #4338ca; }")
            .append(".status { display: inline-block; padding: 4px 12px; border-radius: 12px; font-size: 14px; font-weight: 600; text-transform: uppercase; ")
            .append(invoice.getStatus() == InvoiceStatus.PAID ? "background: #dcfce7; color: #15803d;" : "background: #fee2e2; color: #b91c1c;")
            .append(" }")
            .append("table { width: 100%; border-collapse: collapse; margin-top: 25px; }")
            .append("th { background-color: #f8fafc; padding: 12px; text-align: left; font-size: 13px; text-transform: uppercase; color: #64748b; border-bottom: 1px solid #cbd5e1; }")
            .append("td { padding: 12px; border-bottom: 1px solid #e2e8f0; font-size: 14px; }")
            .append(".total-row { font-size: 18px; font-weight: bold; color: #0f172a; text-align: right; margin-top: 20px; }")
            .append("</style></head><body>")
            .append("<div class='invoice-box'>")
            .append("<div class='header'><div><div class='brand'>SmartLB-AI</div><div>Cloud Load Balancer as a Service</div></div>")
            .append("<div><h2>INVOICE</h2><div>#").append(invoice.getInvoiceNumber()).append("</div><div class='status'>").append(invoice.getStatus()).append("</div></div></div>")
            .append("<div style='margin-top: 20px; display: flex; justify-content: space-between;'>")
            .append("<div><strong>Billed To:</strong><br>Tenant ID: ").append(invoice.getTenantId()).append("<br>Plan: ").append(invoice.getPlanKey().toUpperCase()).append("</div>")
            .append("<div><strong>Issue Date:</strong> ").append(invoice.getIssuedAt()).append("<br><strong>Due Date:</strong> ").append(invoice.getDueDate()).append("</div></div>")
            .append("<table><thead><tr><th>Description</th><th>Qty</th><th>Unit Price</th><th>Total</th></tr></thead><tbody>");

        for (InvoiceLineItem item : invoice.getLineItems()) {
            html.append("<tr><td>").append(item.getDescription()).append("</td>")
                .append("<td>").append(item.getQuantity()).append("</td>")
                .append("<td>$").append(item.getUnitPrice()).append("</td>")
                .append("<td>$").append(item.getTotalPrice()).append("</td></tr>");
        }

        html.append("</tbody></table>")
            .append("<div class='total-row'>Total: $").append(invoice.getTotalAmount()).append(" ").append(invoice.getCurrency()).append("</div>")
            .append("<div style='margin-top: 40px; font-size: 12px; color: #94a3b8; text-align: center;'>Thank you for using SmartLB-AI. For questions, contact support@smartlb.net.</div>")
            .append("</div></body></html>");

        return html.toString();
    }

    public InvoiceResponse toResponse(Invoice invoice) {
        List<InvoiceLineItemResponse> items = invoice.getLineItems().stream()
            .map(item -> new InvoiceLineItemResponse(
                item.getId(),
                item.getDescription(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getTotalPrice()
            ))
            .toList();

        return new InvoiceResponse(
            invoice.getId(),
            invoice.getInvoiceNumber(),
            invoice.getTenantId(),
            invoice.getSubscriptionId(),
            invoice.getPlanKey(),
            invoice.getBillingPeriodStart(),
            invoice.getBillingPeriodEnd(),
            invoice.getBasePlanFee(),
            invoice.getOverageFee(),
            invoice.getDiscountAmount(),
            invoice.getTaxAmount(),
            invoice.getTotalAmount(),
            invoice.getCurrency(),
            invoice.getStatus(),
            invoice.getIssuedAt(),
            invoice.getDueDate(),
            invoice.getPaidAt(),
            items
        );
    }
}

