package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.UsageAggregate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@Slf4j
public class BillingCalculationService {

    public record BillCalculationResult(
        BigDecimal basePlanFee,
        long billableRequests,
        long overageRequests,
        BigDecimal overageFee,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount
    ) {}

    public BillCalculationResult calculatePeriodBill(
        SubscriptionPlan plan,
        UsageAggregate usage,
        BigDecimal discountAmount,
        BigDecimal taxRatePercent
    ) {
        BigDecimal basePlanFee = plan.getPriceMonthly().setScale(2, RoundingMode.HALF_UP);

        long totalRequests = usage != null ? usage.getTotalRequests() : 0L;
        long quota = plan.getMonthlyRequestQuota();
        long overageRequests = Math.max(0L, totalRequests - quota);

        BigDecimal overageFee = BigDecimal.ZERO;
        if (overageRequests > 0 && plan.getOveragePricePerThousandRequests() != null) {
            long thousands = (overageRequests + 999L) / 1000L; // Ceiling division
            overageFee = plan.getOveragePricePerThousandRequests()
                .multiply(BigDecimal.valueOf(thousands))
                .setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal discount = discountAmount != null ? discountAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal taxableSubtotal = basePlanFee.add(overageFee).subtract(discount);
        if (taxableSubtotal.compareTo(BigDecimal.ZERO) < 0) {
            taxableSubtotal = BigDecimal.ZERO;
        }

        BigDecimal taxAmount = BigDecimal.ZERO;
        if (taxRatePercent != null && taxRatePercent.compareTo(BigDecimal.ZERO) > 0) {
            taxAmount = taxableSubtotal.multiply(taxRatePercent)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }

        BigDecimal totalAmount = taxableSubtotal.add(taxAmount).setScale(2, RoundingMode.HALF_UP);

        return new BillCalculationResult(
            basePlanFee,
            totalRequests,
            overageRequests,
            overageFee,
            discount,
            taxAmount,
            totalAmount
        );
    }
}

