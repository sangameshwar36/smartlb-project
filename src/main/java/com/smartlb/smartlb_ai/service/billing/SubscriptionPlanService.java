package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanRequest;
import com.smartlb.smartlb_ai.dto.billing.SubscriptionPlanResponse;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.enums.PlanTier;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SubscriptionPlanRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionPlanService {

    private final SubscriptionPlanRepository planRepository;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bootstrapDefaultPlans() {
        if (planRepository.count() > 0) {
            return;
        }

        log.info("Bootstrapping default subscription plans...");

        createOrSavePlan(SubscriptionPlan.builder()
            .planKey("free")
            .name("Free Tier")
            .description("For hobbyists and individual developers getting started.")
            .tier(PlanTier.FREE)
            .priceMonthly(BigDecimal.ZERO)
            .currency("USD")
            .maxWebsites(1)
            .maxBackendsPerWebsite(2)
            .monthlyRequestQuota(100_000L)
            .maxBandwidthBytes(10L * 1024 * 1024 * 1024)
            .overagePricePerThousandRequests(new BigDecimal("0.1000"))
            .allowIntelligentRouting(false)
            .allowPredictiveScaling(false)
            .allowAnomalyDetection(false)
            .allowCustomSla(false)
            .allowMultiRegion(false)
            .prioritySupport(false)
            .isActive(true)
            .build());

        createOrSavePlan(SubscriptionPlan.builder()
            .planKey("starter")
            .name("Starter")
            .description("Ideal for small teams and growing applications.")
            .tier(PlanTier.STARTER)
            .priceMonthly(new BigDecimal("29.00"))
            .currency("USD")
            .maxWebsites(5)
            .maxBackendsPerWebsite(10)
            .monthlyRequestQuota(1_000_000L)
            .maxBandwidthBytes(100L * 1024 * 1024 * 1024)
            .overagePricePerThousandRequests(new BigDecimal("0.0500"))
            .allowIntelligentRouting(false)
            .allowPredictiveScaling(false)
            .allowAnomalyDetection(true)
            .allowCustomSla(false)
            .allowMultiRegion(false)
            .prioritySupport(false)
            .isActive(true)
            .build());

        createOrSavePlan(SubscriptionPlan.builder()
            .planKey("professional")
            .name("Professional")
            .description("Full power for scaling production workloads and intelligent routing.")
            .tier(PlanTier.PROFESSIONAL)
            .priceMonthly(new BigDecimal("99.00"))
            .currency("USD")
            .maxWebsites(20)
            .maxBackendsPerWebsite(50)
            .monthlyRequestQuota(10_000_000L)
            .maxBandwidthBytes(1024L * 1024 * 1024 * 1024)
            .overagePricePerThousandRequests(new BigDecimal("0.0300"))
            .allowIntelligentRouting(true)
            .allowPredictiveScaling(true)
            .allowAnomalyDetection(true)
            .allowCustomSla(true)
            .allowMultiRegion(false)
            .prioritySupport(false)
            .isActive(true)
            .build());

        createOrSavePlan(SubscriptionPlan.builder()
            .planKey("enterprise")
            .name("Enterprise")
            .description("Global multi-region infrastructure, unlimited resources, and priority SLA.")
            .tier(PlanTier.ENTERPRISE)
            .priceMonthly(new BigDecimal("299.00"))
            .currency("USD")
            .maxWebsites(-1)
            .maxBackendsPerWebsite(-1)
            .monthlyRequestQuota(100_000_000L)
            .maxBandwidthBytes(10L * 1024 * 1024 * 1024 * 1024)
            .overagePricePerThousandRequests(new BigDecimal("0.0150"))
            .allowIntelligentRouting(true)
            .allowPredictiveScaling(true)
            .allowAnomalyDetection(true)
            .allowCustomSla(true)
            .allowMultiRegion(true)
            .prioritySupport(true)
            .isActive(true)
            .build());

        log.info("Default subscription plans initialized successfully.");
    }

    private void createOrSavePlan(SubscriptionPlan plan) {
        if (!planRepository.existsByPlanKey(plan.getPlanKey())) {
            planRepository.save(plan);
        }
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> getActivePlans() {
        return planRepository.findByIsActiveTrue().stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> getAllPlans() {
        return planRepository.findAll().stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionPlanResponse getPlanById(Long id) {
        SubscriptionPlan plan = planRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", "id", id));
        return toResponse(plan);
    }

    @Transactional(readOnly = true)
    public SubscriptionPlan getPlanEntityByKey(String planKey) {
        return planRepository.findByPlanKey(planKey)
            .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", "planKey", planKey));
    }

    @Transactional
    public SubscriptionPlanResponse createPlan(SubscriptionPlanRequest request) {
        if (planRepository.existsByPlanKey(request.planKey())) {
            throw new ConflictException("Plan key '" + request.planKey() + "' already exists.");
        }

        SubscriptionPlan plan = SubscriptionPlan.builder()
            .planKey(request.planKey().toLowerCase().trim())
            .name(request.name().trim())
            .description(request.description())
            .tier(request.tier())
            .priceMonthly(request.priceMonthly())
            .currency(request.currency().toUpperCase().trim())
            .maxWebsites(request.maxWebsites())
            .maxBackendsPerWebsite(request.maxBackendsPerWebsite())
            .monthlyRequestQuota(request.monthlyRequestQuota())
            .maxBandwidthBytes(request.maxBandwidthBytes())
            .overagePricePerThousandRequests(request.overagePricePerThousandRequests())
            .allowIntelligentRouting(request.allowIntelligentRouting())
            .allowPredictiveScaling(request.allowPredictiveScaling())
            .allowAnomalyDetection(request.allowAnomalyDetection())
            .allowCustomSla(request.allowCustomSla())
            .allowMultiRegion(request.allowMultiRegion())
            .prioritySupport(request.prioritySupport())
            .isActive(request.isActive())
            .build();

        return toResponse(planRepository.save(plan));
    }

    @Transactional
    public SubscriptionPlanResponse updatePlan(Long id, SubscriptionPlanRequest request) {
        SubscriptionPlan plan = planRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", "id", id));

        plan.setName(request.name().trim());
        plan.setDescription(request.description());
        plan.setTier(request.tier());
        plan.setPriceMonthly(request.priceMonthly());
        plan.setCurrency(request.currency().toUpperCase().trim());
        plan.setMaxWebsites(request.maxWebsites());
        plan.setMaxBackendsPerWebsite(request.maxBackendsPerWebsite());
        plan.setMonthlyRequestQuota(request.monthlyRequestQuota());
        plan.setMaxBandwidthBytes(request.maxBandwidthBytes());
        plan.setOveragePricePerThousandRequests(request.overagePricePerThousandRequests());
        plan.setAllowIntelligentRouting(request.allowIntelligentRouting());
        plan.setAllowPredictiveScaling(request.allowPredictiveScaling());
        plan.setAllowAnomalyDetection(request.allowAnomalyDetection());
        plan.setAllowCustomSla(request.allowCustomSla());
        plan.setAllowMultiRegion(request.allowMultiRegion());
        plan.setPrioritySupport(request.prioritySupport());
        plan.setActive(request.isActive());

        return toResponse(planRepository.save(plan));
    }

    public SubscriptionPlanResponse toResponse(SubscriptionPlan plan) {
        return new SubscriptionPlanResponse(
            plan.getId(),
            plan.getPlanKey(),
            plan.getName(),
            plan.getDescription(),
            plan.getTier(),
            plan.getPriceMonthly(),
            plan.getCurrency(),
            plan.getMaxWebsites(),
            plan.getMaxBackendsPerWebsite(),
            plan.getMonthlyRequestQuota(),
            plan.getMaxBandwidthBytes(),
            plan.getOveragePricePerThousandRequests(),
            plan.isAllowIntelligentRouting(),
            plan.isAllowPredictiveScaling(),
            plan.isAllowAnomalyDetection(),
            plan.isAllowCustomSla(),
            plan.isAllowMultiRegion(),
            plan.isPrioritySupport(),
            plan.isActive(),
            plan.getCreatedAt(),
            plan.getUpdatedAt()
        );
    }
}

