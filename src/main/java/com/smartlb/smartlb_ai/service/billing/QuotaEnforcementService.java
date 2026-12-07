package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.billing.QuotaStatusResponse;
import com.smartlb.smartlb_ai.dto.billing.UsageSummaryResponse;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.exception.QuotaExceededException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class QuotaEnforcementService {

    private final SubscriptionLifecycleService lifecycleService;
    private final UsageMeteringService usageMeteringService;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendRepository;

    @Transactional(readOnly = true)
    public void validateWebsiteCreationQuota(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        assertSubscriptionActive(sub);

        SubscriptionPlan plan = sub.getPlan();
        if (plan.getMaxWebsites() == -1) {
            return; // Unlimited
        }

        long currentWebsites = websiteRepository.countByTenantId(tenantId);
        if (currentWebsites >= plan.getMaxWebsites()) {
            throw new QuotaExceededException(String.format(
                "Website quota reached for plan '%s' (%d/%d). Please upgrade your subscription to register additional websites.",
                plan.getName(), currentWebsites, plan.getMaxWebsites()
            ));
        }
    }

    @Transactional(readOnly = true)
    public void validateBackendServerCreationQuota(Long tenantId, Long websiteId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        assertSubscriptionActive(sub);

        SubscriptionPlan plan = sub.getPlan();
        if (plan.getMaxBackendsPerWebsite() == -1) {
            return; // Unlimited
        }

        long currentBackends = backendRepository.countByWebsiteId(websiteId);
        if (currentBackends >= plan.getMaxBackendsPerWebsite()) {
            throw new QuotaExceededException(String.format(
                "Backend server quota reached for this website on plan '%s' (%d/%d). Please upgrade your subscription to add more backends.",
                plan.getName(), currentBackends, plan.getMaxBackendsPerWebsite()
            ));
        }
    }

    @Transactional(readOnly = true)
    public void validateIntelligentRoutingQuota(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        assertSubscriptionActive(sub);

        if (!sub.getPlan().isAllowIntelligentRouting()) {
            throw new QuotaExceededException(String.format(
                "Intelligent AI routing is not included in the '%s' plan. Please upgrade to Professional or Enterprise.",
                sub.getPlan().getName()
            ));
        }
    }

    @Transactional(readOnly = true)
    public void validateMultiRegionQuota(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        assertSubscriptionActive(sub);

        if (!sub.getPlan().isAllowMultiRegion()) {
            throw new QuotaExceededException(String.format(
                "Multi-region deployment management requires an Enterprise subscription. Current plan: '%s'.",
                sub.getPlan().getName()
            ));
        }
    }

    @Transactional(readOnly = true)
    public void validateCustomSlaQuota(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        assertSubscriptionActive(sub);

        if (!sub.getPlan().isAllowCustomSla()) {
            throw new QuotaExceededException(String.format(
                "Custom SLA tier configuration requires a Professional or Enterprise subscription. Current plan: '%s'.",
                sub.getPlan().getName()
            ));
        }
    }

    @Transactional(readOnly = true)
    public QuotaStatusResponse getQuotaStatus(Long tenantId) {
        TenantSubscription sub = lifecycleService.getOrCreateTenantSubscription(tenantId);
        SubscriptionPlan plan = sub.getPlan();
        UsageSummaryResponse usage = usageMeteringService.getCurrentUsage(tenantId);

        int websiteUsage = usage.currentWebsites();
        int websiteLimit = plan.getMaxWebsites();
        double websiteUsagePercent = websiteLimit > 0 ? (double) websiteUsage / websiteLimit * 100.0 : 0.0;
        boolean websiteLimitExceeded = websiteLimit > 0 && websiteUsage >= websiteLimit;

        int backendUsage = usage.currentBackends();
        int backendLimit = plan.getMaxBackendsPerWebsite();
        double backendUsagePercent = backendLimit > 0 ? (double) backendUsage / backendLimit * 100.0 : 0.0;
        boolean backendLimitExceeded = backendLimit > 0 && backendUsage >= backendLimit;

        long requestUsage = usage.totalRequests();
        long requestQuota = plan.getMonthlyRequestQuota();
        double requestUsagePercent = requestQuota > 0 ? (double) requestUsage / requestQuota * 100.0 : 0.0;
        boolean requestQuotaExceeded = requestQuota > 0 && requestUsage >= requestQuota;

        long bandwidthUsage = usage.totalBytesTransferred();
        long bandwidthLimit = plan.getMaxBandwidthBytes();
        double bandwidthUsagePercent = bandwidthLimit > 0 ? (double) bandwidthUsage / bandwidthLimit * 100.0 : 0.0;

        return new QuotaStatusResponse(
            tenantId,
            plan.getPlanKey(),
            plan.getName(),
            websiteUsage,
            websiteLimit,
            websiteUsagePercent,
            websiteLimitExceeded,
            backendUsage,
            backendLimit,
            backendUsagePercent,
            backendLimitExceeded,
            requestUsage,
            requestQuota,
            requestUsagePercent,
            requestQuotaExceeded,
            bandwidthUsage,
            bandwidthLimit,
            bandwidthUsagePercent,
            plan.isAllowIntelligentRouting(),
            plan.isAllowPredictiveScaling(),
            plan.isAllowAnomalyDetection(),
            plan.isAllowCustomSla(),
            plan.isAllowMultiRegion()
        );
    }

    private void assertSubscriptionActive(TenantSubscription sub) {
        if (sub.getStatus() == SubscriptionStatus.SUSPENDED) {
            throw new QuotaExceededException("Tenant subscription is SUSPENDED. Please contact billing support.");
        }
        if (sub.getStatus() == SubscriptionStatus.EXPIRED) {
            throw new QuotaExceededException("Tenant subscription has EXPIRED. Please renew your plan to continue creating resources.");
        }
    }
}

