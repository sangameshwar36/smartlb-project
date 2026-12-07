package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.DashboardSummaryResponse;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service providing configuration summary counts for the tenant management dashboard.
 */
@Service
public class DashboardService {

    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final RoutingPolicyRepository routingPolicyRepository;
    private final TenantAccessValidator accessValidator;

    public DashboardService(
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        RoutingPolicyRepository routingPolicyRepository,
        TenantAccessValidator accessValidator
    ) {
        this.websiteRepository = websiteRepository;
        this.backendServerRepository = backendServerRepository;
        this.routingPolicyRepository = routingPolicyRepository;
        this.accessValidator = accessValidator;
    }

    /**
     * Compute actual configuration metrics for an authorized tenant.
     * All values originate from database queries — no fake live metrics.
     */
    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary(Long tenantId) {
        Tenant tenant = accessValidator.verifyAndGetTenant(tenantId);

        long totalWebsites = websiteRepository.countByTenant(tenant);
        long totalServers = backendServerRepository.countByWebsite_Tenant(tenant);
        long enabledServers = backendServerRepository.countByWebsite_TenantAndEnabledTrue(tenant);
        long totalPolicies = routingPolicyRepository.countByWebsite_Tenant(tenant);

        return new DashboardSummaryResponse(totalWebsites, totalServers, enabledServers, totalPolicies);
    }
}
