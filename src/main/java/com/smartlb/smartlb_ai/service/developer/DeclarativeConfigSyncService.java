package com.smartlb.smartlb_ai.service.developer;

import com.smartlb.smartlb_ai.dto.iac.*;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.smartlb.smartlb_ai.service.compliance.PolicyAsCodeEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeclarativeConfigSyncService {

    private final TenantRepository tenantRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final RoutingPolicyRepository routingPolicyRepository;
    private final EdgeRuleRepository edgeRuleRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final TargetSecurityValidator targetSecurityValidator;
    private final AuditLoggingService auditLoggingService;

    @Autowired(required = false)
    private PolicyAsCodeEngine policyAsCodeEngine;

    public void setPolicyAsCodeEngine(PolicyAsCodeEngine policyAsCodeEngine) {
        this.policyAsCodeEngine = policyAsCodeEngine;
    }

    @Autowired(required = false)
    private com.smartlb.smartlb_ai.service.domain.DomainOwnershipVerifier domainOwnershipVerifier;

    public void setDomainOwnershipVerifier(com.smartlb.smartlb_ai.service.domain.DomainOwnershipVerifier domainOwnershipVerifier) {
        this.domainOwnershipVerifier = domainOwnershipVerifier;
    }

    /**
     * Dry-run diff engine: compares submitted declarative manifest against live state.
     * Returns structured change actions (CREATE, UPDATE, NO_CHANGE, DELETE_PREVIEW) without mutating database.
     */
    @Transactional(readOnly = true)
    public IacPlanResult plan(Long tenantId, DeclarativeManifestDto manifest) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

        List<IacPlanResult.IacResourceChange> changes = new ArrayList<>();
        List<Website> liveWebsites = websiteRepository.findByTenant(tenant);
        Map<String, Website> liveWebsiteMap = liveWebsites.stream()
            .collect(Collectors.toMap(w -> w.getDomain().toLowerCase(), w -> w, (a, b) -> a));

        Set<String> processedDomains = new HashSet<>();
        int createCount = 0;
        int updateCount = 0;
        int deleteCount = 0;
        int noChangeCount = 0;

        List<DeclarativeManifestDto.WebsiteSpecDto> requestedWebsites =
            manifest.getSpec() != null && manifest.getSpec().getWebsites() != null
                ? manifest.getSpec().getWebsites()
                : Collections.emptyList();

        for (DeclarativeManifestDto.WebsiteSpecDto wSpec : requestedWebsites) {
            String domain = wSpec.getDomain().trim().toLowerCase();
            processedDomains.add(domain);

            Website liveWeb = liveWebsiteMap.get(domain);
            if (liveWeb == null) {
                // Check cross-tenant domain collision
                Optional<Website> crossTenant = websiteRepository.findByDomain(domain);
                if (crossTenant.isPresent() && !crossTenant.get().getTenant().getId().equals(tenantId)) {
                    throw new ConflictException("Domain '" + domain + "' is already registered to another tenant");
                }

                changes.add(new IacPlanResult.IacResourceChange(
                    "WEBSITE",
                    wSpec.getName() + " (" + domain + ")",
                    "CREATE",
                    "New website to be created"
                ));
                createCount++;

                if (wSpec.getRoutingPolicy() != null) {
                    changes.add(new IacPlanResult.IacResourceChange(
                        "ROUTING_POLICY",
                        domain + " Routing",
                        "CREATE",
                        "Algorithm: " + wSpec.getRoutingPolicy().getAlgorithm()
                    ));
                    createCount++;
                }

                if (wSpec.getBackends() != null) {
                    for (DeclarativeManifestDto.BackendSpecDto bSpec : wSpec.getBackends()) {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "BACKEND",
                            bSpec.getName() + " (" + bSpec.getHost() + ":" + bSpec.getPort() + ")",
                            "CREATE",
                            "Weight: " + bSpec.getWeight() + ", Enabled: " + bSpec.isEnabled()
                        ));
                        createCount++;
                    }
                }

                if (wSpec.getEdgeRules() != null) {
                    for (DeclarativeManifestDto.EdgeRuleSpecDto rSpec : wSpec.getEdgeRules()) {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "EDGE_RULE",
                            rSpec.getName() + " (" + rSpec.getPathPattern() + ")",
                            "CREATE",
                            "Action: " + rSpec.getAction()
                        ));
                        createCount++;
                    }
                }
            } else {
                // Compare live website vs spec
                boolean webChanged = !Objects.equals(liveWeb.getName(), wSpec.getName());
                if (wSpec.getStreamingProtocols() != null) {
                    if (liveWeb.isAllowWebSockets() != wSpec.getStreamingProtocols().isAllowWebSockets() ||
                        liveWeb.isAllowSseStreaming() != wSpec.getStreamingProtocols().isAllowSseStreaming() ||
                        liveWeb.isAllowGrpcHttp2() != wSpec.getStreamingProtocols().isAllowGrpcHttp2()) {
                        webChanged = true;
                    }
                }

                if (webChanged) {
                    changes.add(new IacPlanResult.IacResourceChange(
                        "WEBSITE",
                        liveWeb.getName() + " (" + domain + ")",
                        "UPDATE",
                        "Updating website properties / streaming flags"
                    ));
                    updateCount++;
                } else {
                    changes.add(new IacPlanResult.IacResourceChange(
                        "WEBSITE",
                        liveWeb.getName() + " (" + domain + ")",
                        "NO_CHANGE",
                        "In sync"
                    ));
                    noChangeCount++;
                }

                // Routing policy diff
                Optional<RoutingPolicy> livePolicy = routingPolicyRepository.findByWebsite(liveWeb);
                if (wSpec.getRoutingPolicy() != null) {
                    String reqAlg = wSpec.getRoutingPolicy().getAlgorithm();
                    if (livePolicy.isEmpty() || !livePolicy.get().getStrategy().name().equalsIgnoreCase(reqAlg)) {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "ROUTING_POLICY",
                            domain + " Routing",
                            livePolicy.isEmpty() ? "CREATE" : "UPDATE",
                            "Switching algorithm to: " + reqAlg
                        ));
                        if (livePolicy.isEmpty()) createCount++; else updateCount++;
                    } else {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "ROUTING_POLICY",
                            domain + " Routing",
                            "NO_CHANGE",
                            "Algorithm: " + reqAlg
                        ));
                        noChangeCount++;
                    }
                }

                // Backend servers diff
                List<BackendServer> liveServers = backendServerRepository.findByWebsite(liveWeb);
                Map<String, BackendServer> liveServerMap = liveServers.stream()
                    .collect(Collectors.toMap(s -> s.getHost() + ":" + s.getPort(), s -> s, (a, b) -> a));
                Set<String> processedServers = new HashSet<>();

                if (wSpec.getBackends() != null) {
                    for (DeclarativeManifestDto.BackendSpecDto bSpec : wSpec.getBackends()) {
                        String key = bSpec.getHost() + ":" + bSpec.getPort();
                        processedServers.add(key);

                        BackendServer liveSrv = liveServerMap.get(key);
                        if (liveSrv == null) {
                            changes.add(new IacPlanResult.IacResourceChange(
                                "BACKEND",
                                bSpec.getName() + " (" + key + ")",
                                "CREATE",
                                "New upstream backend"
                            ));
                            createCount++;
                        } else {
                            boolean srvChanged = !Objects.equals(liveSrv.getName(), bSpec.getName()) ||
                                                 liveSrv.getWeight() != bSpec.getWeight() ||
                                                 liveSrv.isEnabled() != bSpec.isEnabled();
                            if (srvChanged) {
                                changes.add(new IacPlanResult.IacResourceChange(
                                    "BACKEND",
                                    liveSrv.getName() + " (" + key + ")",
                                    "UPDATE",
                                    "Weight: " + bSpec.getWeight() + ", Enabled: " + bSpec.isEnabled()
                                ));
                                updateCount++;
                            } else {
                                changes.add(new IacPlanResult.IacResourceChange(
                                    "BACKEND",
                                    liveSrv.getName() + " (" + key + ")",
                                    "NO_CHANGE",
                                    "In sync"
                                ));
                                noChangeCount++;
                            }
                        }
                    }
                }

                for (BackendServer srv : liveServers) {
                    String key = srv.getHost() + ":" + srv.getPort();
                    if (!processedServers.contains(key)) {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "BACKEND",
                            srv.getName() + " (" + key + ")",
                            "DELETE_PREVIEW",
                            "Server present in live state but missing from manifest"
                        ));
                        deleteCount++;
                    }
                }

                // Edge rules diff
                List<EdgeRule> liveRules = edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(liveWeb.getId());
                Map<String, EdgeRule> liveRuleMap = liveRules.stream()
                    .collect(Collectors.toMap(EdgeRule::getName, r -> r, (a, b) -> a));
                Set<String> processedRules = new HashSet<>();

                if (wSpec.getEdgeRules() != null) {
                    for (DeclarativeManifestDto.EdgeRuleSpecDto rSpec : wSpec.getEdgeRules()) {
                        processedRules.add(rSpec.getName());
                        EdgeRule liveRule = liveRuleMap.get(rSpec.getName());
                        if (liveRule == null) {
                            changes.add(new IacPlanResult.IacResourceChange(
                                "EDGE_RULE",
                                rSpec.getName() + " (" + rSpec.getPathPattern() + ")",
                                "CREATE",
                                "New edge rule"
                            ));
                            createCount++;
                        } else {
                            boolean ruleChanged = !Objects.equals(liveRule.getPathPattern(), rSpec.getPathPattern()) ||
                                                  !Objects.equals(liveRule.getAction().name(), rSpec.getAction()) ||
                                                  liveRule.getPriority() != rSpec.getPriority() ||
                                                  liveRule.isEnabled() != rSpec.isEnabled();
                            if (ruleChanged) {
                                changes.add(new IacPlanResult.IacResourceChange(
                                    "EDGE_RULE",
                                    liveRule.getName() + " (" + liveRule.getPathPattern() + ")",
                                    "UPDATE",
                                    "Updating action/priority"
                                ));
                                updateCount++;
                            } else {
                                changes.add(new IacPlanResult.IacResourceChange(
                                    "EDGE_RULE",
                                    liveRule.getName() + " (" + liveRule.getPathPattern() + ")",
                                    "NO_CHANGE",
                                    "In sync"
                                ));
                                noChangeCount++;
                            }
                        }
                    }
                }

                for (EdgeRule rule : liveRules) {
                    if (!processedRules.contains(rule.getName())) {
                        changes.add(new IacPlanResult.IacResourceChange(
                            "EDGE_RULE",
                            rule.getName() + " (" + rule.getPathPattern() + ")",
                            "DELETE_PREVIEW",
                            "Rule present in live state but missing from manifest"
                        ));
                        deleteCount++;
                    }
                }
            }
        }

        // Websites present in DB but not in manifest
        for (Website web : liveWebsites) {
            if (!processedDomains.contains(web.getDomain().toLowerCase())) {
                changes.add(new IacPlanResult.IacResourceChange(
                    "WEBSITE",
                    web.getName() + " (" + web.getDomain() + ")",
                    "DELETE_PREVIEW",
                    "Website present in live state but missing from manifest"
                ));
                deleteCount++;
            }
        }

        boolean drift = (createCount > 0 || updateCount > 0 || deleteCount > 0);

        return IacPlanResult.builder()
            .tenantId(tenantId)
            .driftDetected(drift)
            .summary(IacPlanResult.IacPlanSummary.builder()
                .createCount(createCount)
                .updateCount(updateCount)
                .deleteCount(deleteCount)
                .noChangeCount(noChangeCount)
                .build())
            .changes(changes)
            .build();
    }

    /**
     * Idempotently reconciles websites, backends, routing policies, and edge rules.
     * Enforces SSRF shields and logs immutable audit records.
     */
    @Transactional
    public IacApplyResult apply(Long tenantId, DeclarativeManifestDto manifest) {
        tenantAccessValidator.verifyPermission(tenantId, "websites:write");
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

        List<DeclarativeManifestDto.WebsiteSpecDto> requestedWebsites =
            manifest.getSpec() != null && manifest.getSpec().getWebsites() != null
                ? manifest.getSpec().getWebsites()
                : Collections.emptyList();

        // 1. Policy-as-Code Guardrails pre-evaluation (Strict PCI-DSS / SOC 2 / Rate Limits)
        if (policyAsCodeEngine != null) {
            policyAsCodeEngine.validateManifestForApply(tenantId, manifest);
        }

        // 2. SSRF Pre-validation across all backend targets in the manifest
        for (DeclarativeManifestDto.WebsiteSpecDto wSpec : requestedWebsites) {
            if (wSpec.getBackends() != null) {
                for (DeclarativeManifestDto.BackendSpecDto bSpec : wSpec.getBackends()) {
                    if (!targetSecurityValidator.isTargetAllowed(bSpec.getHost(), bSpec.getPort())) {
                        throw new BadRequestException("Backend target " + bSpec.getHost() + ":" + bSpec.getPort() + " is disallowed by SSRF security policy");
                    }
                }
            }
        }

        int websitesReconciled = 0;
        int backendsReconciled = 0;
        int edgeRulesReconciled = 0;

        for (DeclarativeManifestDto.WebsiteSpecDto wSpec : requestedWebsites) {
            String domain = wSpec.getDomain().trim().toLowerCase();

            Website website = websiteRepository.findByDomain(domain).orElseGet(() -> {
                // Same ownership rule as the REST API: a manifest cannot activate traffic for a
                // domain the tenant has not proven it controls. Without a verifier, fail closed.
                boolean verificationRequired = domainOwnershipVerifier == null
                    || domainOwnershipVerifier.requiresVerification(domain);
                Website newWeb = Website.builder()
                    .tenant(tenant)
                    .name(wSpec.getName().trim())
                    .domain(domain)
                    .status(WebsiteStatus.ACTIVE)
                    .domainVerified(!verificationRequired)
                    .verificationToken(verificationRequired && domainOwnershipVerifier != null
                        ? domainOwnershipVerifier.newToken() : null)
                    .domainVerifiedAt(verificationRequired ? null : java.time.Instant.now())
                    .build();
                return newWeb;
            });

            if (!website.getTenant().getId().equals(tenantId)) {
                throw new ConflictException("Domain '" + domain + "' belongs to another tenant");
            }

            website.setName(wSpec.getName().trim());
            if (wSpec.getStreamingProtocols() != null) {
                website.setAllowWebSockets(wSpec.getStreamingProtocols().isAllowWebSockets());
                website.setAllowSseStreaming(wSpec.getStreamingProtocols().isAllowSseStreaming());
                website.setAllowGrpcHttp2(wSpec.getStreamingProtocols().isAllowGrpcHttp2());
            }

            Website savedWeb = websiteRepository.save(website);
            websitesReconciled++;

            // Reconcile Routing Policy
            if (wSpec.getRoutingPolicy() != null) {
                RoutingStrategy strategy = RoutingStrategy.valueOf(wSpec.getRoutingPolicy().getAlgorithm().toUpperCase());
                RoutingPolicy policy = routingPolicyRepository.findByWebsite(savedWeb).orElseGet(() ->
                    RoutingPolicy.builder()
                        .website(savedWeb)
                        .strategy(strategy)
                        .enabled(true)
                        .build()
                );
                policy.setStrategy(strategy);
                routingPolicyRepository.save(policy);
            }

            // Reconcile Backends
            if (wSpec.getBackends() != null) {
                List<BackendServer> existingServers = backendServerRepository.findByWebsite(savedWeb);
                Map<String, BackendServer> srvMap = existingServers.stream()
                    .collect(Collectors.toMap(s -> s.getHost() + ":" + s.getPort(), s -> s, (a, b) -> a));

                for (DeclarativeManifestDto.BackendSpecDto bSpec : wSpec.getBackends()) {
                    String key = bSpec.getHost() + ":" + bSpec.getPort();
                    BackendServer srv = srvMap.get(key);
                    if (srv == null) {
                        srv = BackendServer.builder()
                            .website(savedWeb)
                            .name(bSpec.getName())
                            .host(bSpec.getHost())
                            .port(bSpec.getPort())
                            .weight(bSpec.getWeight() > 0 ? bSpec.getWeight() : 1)
                            .enabled(bSpec.isEnabled())
                            .healthStatus(HealthStatus.HEALTHY)
                            .build();
                    } else {
                        srv.setName(bSpec.getName());
                        srv.setWeight(bSpec.getWeight() > 0 ? bSpec.getWeight() : 1);
                        srv.setEnabled(bSpec.isEnabled());
                    }
                    backendServerRepository.save(srv);
                    backendsReconciled++;
                }
            }

            // Reconcile Edge Rules
            if (wSpec.getEdgeRules() != null) {
                List<EdgeRule> existingRules = edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(savedWeb.getId());
                Map<String, EdgeRule> ruleMap = existingRules.stream()
                    .collect(Collectors.toMap(EdgeRule::getName, r -> r, (a, b) -> a));

                for (DeclarativeManifestDto.EdgeRuleSpecDto rSpec : wSpec.getEdgeRules()) {
                    EdgeRuleAction action = EdgeRuleAction.valueOf(rSpec.getAction().toUpperCase());
                    EdgeRule rule = ruleMap.get(rSpec.getName());
                    if (rule == null) {
                        rule = EdgeRule.builder()
                            .tenantId(tenantId)
                            .websiteId(savedWeb.getId())
                            .name(rSpec.getName())
                            .pathPattern(rSpec.getPathPattern())
                            .pathMatchType(rSpec.getMatchType() != null ? rSpec.getMatchType() : "PREFIX")
                            .action(action)
                            .rateLimitRps(rSpec.getRateLimitRps())
                            .rateLimitBurst(rSpec.getRateLimitBurst())
                            .priority(rSpec.getPriority())
                            .enabled(rSpec.isEnabled())
                            .build();
                    } else {
                        rule.setPathPattern(rSpec.getPathPattern());
                        rule.setPathMatchType(rSpec.getMatchType() != null ? rSpec.getMatchType() : "PREFIX");
                        rule.setAction(action);
                        rule.setRateLimitRps(rSpec.getRateLimitRps());
                        rule.setRateLimitBurst(rSpec.getRateLimitBurst());
                        rule.setPriority(rSpec.getPriority());
                        rule.setEnabled(rSpec.isEnabled());
                    }
                    edgeRuleRepository.save(rule);
                    edgeRulesReconciled++;
                }
            }
        }

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.DEPLOYMENT,
            "IAC_MANIFEST_APPLIED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "DeclarativeManifest",
            "tenant-" + tenantId,
            AuditStatus.SUCCESS,
            Map.of(
                "websitesReconciled", websitesReconciled,
                "backendsReconciled", backendsReconciled,
                "edgeRulesReconciled", edgeRulesReconciled
            ),
            null,
            null
        );

        return IacApplyResult.builder()
            .tenantId(tenantId)
            .appliedAt(Instant.now())
            .success(true)
            .websitesReconciled(websitesReconciled)
            .backendsReconciled(backendsReconciled)
            .edgeRulesReconciled(edgeRulesReconciled)
            .message("Successfully applied declarative configuration for tenant " + tenantId)
            .build();
    }

    /**
     * Exports the tenant's current live state as a clean, portable declarative manifest.
     * Strips secrets, database IDs, and sensitive system attributes.
     */
    @Transactional(readOnly = true)
    public DeclarativeManifestDto export(Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

        List<Website> websites = websiteRepository.findByTenant(tenant);
        List<DeclarativeManifestDto.WebsiteSpecDto> websiteSpecs = new ArrayList<>();

        for (Website web : websites) {
            // Streaming
            DeclarativeManifestDto.StreamingProtocolsDto streaming = DeclarativeManifestDto.StreamingProtocolsDto.builder()
                .allowWebSockets(web.isAllowWebSockets())
                .allowSseStreaming(web.isAllowSseStreaming())
                .allowGrpcHttp2(web.isAllowGrpcHttp2())
                .build();

            // Routing
            Optional<RoutingPolicy> policy = routingPolicyRepository.findByWebsite(web);
            DeclarativeManifestDto.RoutingPolicySpecDto routing = DeclarativeManifestDto.RoutingPolicySpecDto.builder()
                .algorithm(policy.map(p -> p.getStrategy().name()).orElse("ROUND_ROBIN"))
                .build();

            // Backends
            List<BackendServer> servers = backendServerRepository.findByWebsite(web);
            List<DeclarativeManifestDto.BackendSpecDto> backends = servers.stream()
                .map(s -> DeclarativeManifestDto.BackendSpecDto.builder()
                    .name(s.getName())
                    .host(s.getHost())
                    .port(s.getPort())
                    .weight(s.getWeight())
                    .enabled(s.isEnabled())
                    .build())
                .collect(Collectors.toList());

            // Edge Rules
            List<EdgeRule> rules = edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(web.getId());
            List<DeclarativeManifestDto.EdgeRuleSpecDto> edgeRules = rules.stream()
                .map(r -> DeclarativeManifestDto.EdgeRuleSpecDto.builder()
                    .name(r.getName())
                    .pathPattern(r.getPathPattern())
                    .matchType(r.getPathMatchType())
                    .action(r.getAction() != null ? r.getAction().name() : "ALLOW")
                    .rateLimitRps(r.getRateLimitRps())
                    .rateLimitBurst(r.getRateLimitBurst())
                    .priority(r.getPriority())
                    .enabled(r.isEnabled())
                    .build())
                .collect(Collectors.toList());

            websiteSpecs.add(DeclarativeManifestDto.WebsiteSpecDto.builder()
                .name(web.getName())
                .domain(web.getDomain())
                .status(web.getStatus().name())
                .streamingProtocols(streaming)
                .routingPolicy(routing)
                .backends(backends)
                .edgeRules(edgeRules)
                .build());
        }

        return DeclarativeManifestDto.builder()
            .version("smartlb.ai/v1alpha1")
            .kind("TenantConfiguration")
            .metadata(DeclarativeManifestDto.Metadata.builder()
                .tenantId(tenant.getId())
                .name(tenant.getName() + " Configuration")
                .exportedAt(Instant.now().toString())
                .build())
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(websiteSpecs)
                .build())
            .build();
    }
}
