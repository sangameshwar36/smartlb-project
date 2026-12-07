package com.smartlb.smartlb_ai.service.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.edgerule.*;
import com.smartlb.smartlb_ai.entity.EdgeRule;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.EdgeRuleRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * Tenant-scoped Programmable L7 Edge Rules Engine.
 * Evaluates priority-ordered firewall, rate-limiting, and header/path transformation rules
 * directly in the proxy hot path with sub-millisecond in-memory caching.
 */
@Service
@Slf4j
public class EdgeRuleService {

    private final EdgeRuleRepository edgeRuleRepository;
    private final WebsiteRepository websiteRepository;
    private final TokenBucketRateLimiterService rateLimiterService;
    private final BotFingerprintAnalyzer botAnalyzer;
    private final ClientIpResolver clientIpResolver;
    private final TenantAccessValidator tenantAccessValidator;
    private final AuditLoggingService auditLoggingService;
    private final ObjectMapper objectMapper;

    // Fast in-memory cache of enabled edge rules per websiteId
    private final ConcurrentHashMap<Long, List<EdgeRule>> activeRulesCache = new ConcurrentHashMap<>();

    // Runtime telemetry counters
    private final AtomicLong totalEvaluated = new AtomicLong(0);
    private final AtomicLong totalBlocked = new AtomicLong(0);
    private final AtomicLong totalChallenged = new AtomicLong(0);
    private final AtomicLong totalRateLimited = new AtomicLong(0);
    private final ConcurrentHashMap<String, AtomicLong> botSignatureHits = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> ruleHitMap = new ConcurrentHashMap<>();

    public EdgeRuleService(
        EdgeRuleRepository edgeRuleRepository,
        WebsiteRepository websiteRepository,
        TokenBucketRateLimiterService rateLimiterService,
        BotFingerprintAnalyzer botAnalyzer,
        ClientIpResolver clientIpResolver,
        TenantAccessValidator tenantAccessValidator,
        @Autowired(required = false) AuditLoggingService auditLoggingService,
        @Autowired(required = false) ObjectMapper objectMapper
    ) {
        this.edgeRuleRepository = edgeRuleRepository;
        this.websiteRepository = websiteRepository;
        this.rateLimiterService = rateLimiterService;
        this.botAnalyzer = botAnalyzer;
        this.clientIpResolver = clientIpResolver;
        this.tenantAccessValidator = tenantAccessValidator;
        this.auditLoggingService = auditLoggingService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * Evaluates incoming request against website edge rules in the proxy hot path.
     */
    public EdgeRuleEvaluationResult evaluateRules(
        Website website,
        HttpServletRequest request,
        String clientIp,
        String targetPath
    ) {
        if (website == null || website.getId() == null) {
            return EdgeRuleEvaluationResult.allow();
        }

        totalEvaluated.incrementAndGet();

        // Safe client IP resolution with anti-spoofing
        String verifiedIp = (clientIp != null && !clientIp.isBlank())
            ? clientIp
            : (clientIpResolver != null ? clientIpResolver.resolveClientIp(request) : "127.0.0.1");

        // Bot signature analysis
        BotFingerprintAnalyzer.BotScoreResult botResult = botAnalyzer != null
            ? botAnalyzer.analyze(request, verifiedIp)
            : new BotFingerprintAnalyzer.BotScoreResult(0, "LOW", "HUMAN", List.of());

        if (botResult != null && botResult.isHighRisk()) {
            botSignatureHits.computeIfAbsent(botResult.botType(), k -> new AtomicLong(0)).incrementAndGet();
        }

        // Fetch active rules from sub-millisecond cache
        List<EdgeRule> rules = activeRulesCache.computeIfAbsent(
            website.getId(),
            edgeRuleRepository::findByWebsiteIdAndEnabledTrueOrderByPriorityAsc
        );

        if (rules.isEmpty()) {
            return EdgeRuleEvaluationResult.allow();
        }

        String method = request != null ? request.getMethod() : "GET";
        String country = request != null ? resolveGeoCountry(request) : null;

        for (EdgeRule rule : rules) {
            if (matches(rule, method, targetPath, verifiedIp, country, request)) {
                // Rule matched - record telemetry
                rule.setHitCount(rule.getHitCount() != null ? rule.getHitCount() + 1 : 1L);
                rule.setLastHitAt(Instant.now());
                ruleHitMap.computeIfAbsent(rule.getName(), k -> new AtomicLong(0)).incrementAndGet();

                return executeAction(rule, website, verifiedIp, targetPath, request);
            }
        }

        return EdgeRuleEvaluationResult.allow();
    }

    private boolean matches(
        EdgeRule rule,
        String method,
        String path,
        String clientIp,
        String country,
        HttpServletRequest request
    ) {
        // 1. Method match
        if (rule.getHttpMethod() != null && !rule.getHttpMethod().equalsIgnoreCase("ALL")) {
            if (!rule.getHttpMethod().equalsIgnoreCase(method)) {
                return false;
            }
        }

        // 2. Path match
        if (rule.getPathPattern() != null && !rule.getPathPattern().isBlank()) {
            String pattern = rule.getPathPattern();
            String matchType = rule.getPathMatchType() != null ? rule.getPathMatchType().toUpperCase() : "PREFIX";

            if ("EXACT".equals(matchType)) {
                if (!path.equalsIgnoreCase(pattern)) return false;
            } else if ("REGEX".equals(matchType)) {
                try {
                    if (!Pattern.compile(pattern).matcher(path).matches()) return false;
                } catch (Exception e) {
                    return false;
                }
            } else {
                // Default PREFIX match
                String cleanPrefix = pattern.replaceAll("/\\*$", "");
                if (!path.startsWith(cleanPrefix)) return false;
            }
        }

        // 3. Client IP / CIDR match
        if (rule.getIpCidr() != null && !rule.getIpCidr().isBlank()) {
            if (!matchesIpCidr(clientIp, rule.getIpCidr())) {
                return false;
            }
        }

        // 4. Geo / Country match
        if (rule.getGeoCountry() != null && !rule.getGeoCountry().isBlank()) {
            if (country == null || !rule.getGeoCountry().equalsIgnoreCase(country)) {
                return false;
            }
        }

        // 5. Header match
        if (rule.getHeaderName() != null && !rule.getHeaderName().isBlank() && request != null) {
            String headerVal = request.getHeader(rule.getHeaderName());
            if (headerVal == null) return false;
            if (rule.getHeaderPattern() != null && !rule.getHeaderPattern().isBlank()) {
                if (!headerVal.contains(rule.getHeaderPattern())) return false;
            }
        }

        // 6. Query Param match
        if (rule.getQueryParamName() != null && !rule.getQueryParamName().isBlank() && request != null) {
            String paramVal = request.getParameter(rule.getQueryParamName());
            if (paramVal == null) return false;
            if (rule.getQueryParamPattern() != null && !rule.getQueryParamPattern().isBlank()) {
                if (!paramVal.contains(rule.getQueryParamPattern())) return false;
            }
        }

        return true;
    }

    private EdgeRuleEvaluationResult executeAction(
        EdgeRule rule,
        Website website,
        String clientIp,
        String targetPath,
        HttpServletRequest request
    ) {
        EdgeRuleAction action = rule.getAction();

        if (action == EdgeRuleAction.BLOCK) {
            totalBlocked.incrementAndGet();
            int statusCode = rule.getBlockStatusCode() != null ? rule.getBlockStatusCode() : 403;
            String body = rule.getBlockResponseBody() != null && !rule.getBlockResponseBody().isBlank()
                ? rule.getBlockResponseBody()
                : String.format("{\"error\": \"Request blocked by edge rule\", \"rule\": \"%s\", \"status\": %d}", rule.getName(), statusCode);

            return EdgeRuleEvaluationResult.builder()
                .matched(true)
                .matchedRule(rule)
                .action(EdgeRuleAction.BLOCK)
                .blockStatus(statusCode)
                .responseBody(body)
                .build();
        }

        if (action == EdgeRuleAction.CHALLENGE) {
            totalChallenged.incrementAndGet();
            String challengePayload = String.format("{\"challenge\": \"CAPTCHA_TOKEN_REQUIRED\", \"rule\": \"%s\"}", rule.getName());
            return EdgeRuleEvaluationResult.builder()
                .matched(true)
                .matchedRule(rule)
                .action(EdgeRuleAction.CHALLENGE)
                .blockStatus(403)
                .responseBody(challengePayload)
                .build();
        }

        if (action == EdgeRuleAction.RATE_LIMIT) {
            double rps = rule.getRateLimitRps() != null ? rule.getRateLimitRps() : 10.0;
            int burst = rule.getRateLimitBurst() != null ? rule.getRateLimitBurst() : (int) (rps * 2);

            String bucketKey = String.format("rule:%d:w:%d:ip:%s", rule.getId(), website.getId(), clientIp);
            RateLimitResult rl = rateLimiterService.tryAcquire(bucketKey, rps, burst);

            if (!rl.allowed()) {
                totalRateLimited.incrementAndGet();
                String body = String.format("{\"error\": \"Too Many Requests\", \"limit\": %d, \"retryAfterSeconds\": %d}",
                    rl.limit(), rl.resetSeconds());

                return EdgeRuleEvaluationResult.builder()
                    .matched(true)
                    .matchedRule(rule)
                    .action(EdgeRuleAction.RATE_LIMIT)
                    .blockStatus(429)
                    .responseBody(body)
                    .rateLimitResult(rl)
                    .build();
            }

            return EdgeRuleEvaluationResult.builder()
                .matched(true)
                .matchedRule(rule)
                .action(EdgeRuleAction.RATE_LIMIT)
                .rateLimitResult(rl)
                .build();
        }

        if (action == EdgeRuleAction.TRANSFORM) {
            Map<String, String> addHeaders = new HashMap<>();
            if (rule.getTransformAddHeadersJson() != null && !rule.getTransformAddHeadersJson().isBlank()) {
                try {
                    addHeaders = objectMapper.readValue(rule.getTransformAddHeadersJson(), new TypeReference<>() {});
                } catch (Exception e) {
                    log.warn("Failed to parse transformAddHeadersJson for rule {}: {}", rule.getId(), e.getMessage());
                }
            }

            Set<String> removeHeaders = new HashSet<>();
            if (rule.getTransformRemoveHeaders() != null && !rule.getTransformRemoveHeaders().isBlank()) {
                for (String h : rule.getTransformRemoveHeaders().split(",")) {
                    removeHeaders.add(h.trim().toLowerCase());
                }
            }

            String rewritten = (rule.getTransformRewritePath() != null && !rule.getTransformRewritePath().isBlank())
                ? rule.getTransformRewritePath()
                : targetPath;

            return EdgeRuleEvaluationResult.builder()
                .matched(true)
                .matchedRule(rule)
                .action(EdgeRuleAction.TRANSFORM)
                .headersToAdd(addHeaders)
                .headersToRemove(removeHeaders)
                .rewrittenPath(rewritten)
                .build();
        }

        // Default ALLOW
        return EdgeRuleEvaluationResult.builder()
            .matched(true)
            .matchedRule(rule)
            .action(EdgeRuleAction.ALLOW)
            .build();
    }

    /**
     * Dry-run request simulator for rule testing and bot scoring verification.
     */
    public DryRunSimulationResponse simulateDryRun(Long websiteId, DryRunSimulationRequest simReq) {
        if (websiteId == null || simReq == null) {
            return DryRunSimulationResponse.builder().action(EdgeRuleAction.ALLOW).build();
        }

        BotFingerprintAnalyzer.BotScoreResult botScore = botAnalyzer != null
            ? botAnalyzer.analyzeSignatures(
                simReq.getUserAgent(),
                simReq.getMethod(),
                simReq.getPath(),
                simReq.getClientIp(),
                simReq.getHeaders()
            )
            : new BotFingerprintAnalyzer.BotScoreResult(0, "LOW", "HUMAN", List.of());

        List<EdgeRule> rules = edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(websiteId);
        for (EdgeRule rule : rules) {
            if (matchesSimulation(rule, simReq)) {
                Map<String, String> addHeaders = new HashMap<>();
                if (rule.getTransformAddHeadersJson() != null && !rule.getTransformAddHeadersJson().isBlank()) {
                    try {
                        addHeaders = objectMapper.readValue(rule.getTransformAddHeadersJson(), new TypeReference<>() {});
                    } catch (Exception ignored) {}
                }

                Set<String> removeHeaders = new HashSet<>();
                if (rule.getTransformRemoveHeaders() != null) {
                    for (String h : rule.getTransformRemoveHeaders().split(",")) {
                        removeHeaders.add(h.trim().toLowerCase());
                    }
                }

                return DryRunSimulationResponse.builder()
                    .matched(true)
                    .matchedRuleId(rule.getId())
                    .matchedRuleName(rule.getName())
                    .matchedRulePriority(rule.getPriority())
                    .action(rule.getAction())
                    .blockStatus(rule.getBlockStatusCode() != null ? rule.getBlockStatusCode() : 403)
                    .responseBody(rule.getBlockResponseBody())
                    .headersToAdd(addHeaders)
                    .headersToRemove(removeHeaders)
                    .rewrittenPath(rule.getTransformRewritePath() != null ? rule.getTransformRewritePath() : simReq.getPath())
                    .botScore(botScore.score())
                    .botRiskLevel(botScore.riskLevel())
                    .botType(botScore.botType())
                    .build();
            }
        }

        return DryRunSimulationResponse.builder()
            .matched(false)
            .action(EdgeRuleAction.ALLOW)
            .botScore(botScore.score())
            .botRiskLevel(botScore.riskLevel())
            .botType(botScore.botType())
            .build();
    }

    private boolean matchesSimulation(EdgeRule rule, DryRunSimulationRequest req) {
        if (rule.getHttpMethod() != null && !rule.getHttpMethod().equalsIgnoreCase("ALL")) {
            if (!rule.getHttpMethod().equalsIgnoreCase(req.getMethod())) return false;
        }

        if (rule.getPathPattern() != null && !rule.getPathPattern().isBlank()) {
            String path = req.getPath() != null ? req.getPath() : "/";
            String matchType = rule.getPathMatchType() != null ? rule.getPathMatchType().toUpperCase() : "PREFIX";
            if ("EXACT".equals(matchType)) {
                if (!path.equalsIgnoreCase(rule.getPathPattern())) return false;
            } else if ("REGEX".equals(matchType)) {
                if (!Pattern.compile(rule.getPathPattern()).matcher(path).matches()) return false;
            } else {
                String cleanPrefix = rule.getPathPattern().replaceAll("/\\*$", "");
                if (!path.startsWith(cleanPrefix)) return false;
            }
        }

        if (rule.getIpCidr() != null && !rule.getIpCidr().isBlank()) {
            if (!matchesIpCidr(req.getClientIp(), rule.getIpCidr())) return false;
        }

        if (rule.getGeoCountry() != null && !rule.getGeoCountry().isBlank()) {
            if (req.getGeoCountry() == null || !rule.getGeoCountry().equalsIgnoreCase(req.getGeoCountry())) {
                return false;
            }
        }

        if (rule.getHeaderName() != null && req.getHeaders() != null) {
            String val = req.getHeaders().get(rule.getHeaderName().toLowerCase());
            if (val == null) return false;
            if (rule.getHeaderPattern() != null && !val.contains(rule.getHeaderPattern())) return false;
        }

        return true;
    }

    private boolean matchesIpCidr(String clientIp, String cidrOrIp) {
        if (clientIp == null || cidrOrIp == null) return false;
        if (cidrOrIp.equals(clientIp)) return true;

        if (!cidrOrIp.contains("/")) return false;

        try {
            String[] parts = cidrOrIp.split("/");
            String baseIp = parts[0];
            int prefix = Integer.parseInt(parts[1]);

            byte[] bClient = InetAddress.getByName(clientIp).getAddress();
            byte[] bBase = InetAddress.getByName(baseIp).getAddress();

            if (bClient.length != bBase.length) return false;

            int bytesToCheck = prefix / 8;
            for (int i = 0; i < bytesToCheck; i++) {
                if (bClient[i] != bBase[i]) return false;
            }

            int remBits = prefix % 8;
            if (remBits > 0 && bytesToCheck < bClient.length) {
                int mask = (0xFF << (8 - remBits)) & 0xFF;
                return (bClient[bytesToCheck] & mask) == (bBase[bytesToCheck] & mask);
            }

            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveGeoCountry(HttpServletRequest request) {
        String cf = request.getHeader("CF-IPCountry");
        if (cf != null && !cf.isBlank()) return cf.trim().toUpperCase();
        String xCountry = request.getHeader("X-Country-Code");
        if (xCountry != null && !xCountry.isBlank()) return xCountry.trim().toUpperCase();
        return null;
    }

    // --- CRUD with Tenant IDOR Protection & Audit Logging ---

    @Transactional(readOnly = true)
    public List<EdgeRuleResponse> getRules(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        return edgeRuleRepository.findByTenantIdAndWebsiteIdOrderByPriorityAsc(tenantId, websiteId)
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public EdgeRuleResponse createRule(Long tenantId, Long websiteId, EdgeRuleRequest req, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        EdgeRule rule = EdgeRule.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .name(req.getName())
            .description(req.getDescription())
            .priority(req.getPriority() > 0 ? req.getPriority() : 100)
            .enabled(req.isEnabled())
            .pathPattern(req.getPathPattern())
            .pathMatchType(req.getPathMatchType() != null ? req.getPathMatchType() : "PREFIX")
            .httpMethod(req.getHttpMethod() != null ? req.getHttpMethod() : "ALL")
            .headerName(req.getHeaderName())
            .headerPattern(req.getHeaderPattern())
            .queryParamName(req.getQueryParamName())
            .queryParamPattern(req.getQueryParamPattern())
            .ipCidr(req.getIpCidr())
            .geoCountry(req.getGeoCountry())
            .action(req.getAction() != null ? req.getAction() : EdgeRuleAction.BLOCK)
            .blockStatusCode(req.getBlockStatusCode() != null ? req.getBlockStatusCode() : 403)
            .blockResponseBody(req.getBlockResponseBody())
            .rateLimitRps(req.getRateLimitRps())
            .rateLimitBurst(req.getRateLimitBurst())
            .transformAddHeadersJson(req.getTransformAddHeadersJson())
            .transformRemoveHeaders(req.getTransformRemoveHeaders())
            .transformRewritePath(req.getTransformRewritePath())
            .hitCount(0L)
            .build();

        EdgeRule saved = edgeRuleRepository.save(rule);
        activeRulesCache.remove(websiteId);

        logAudit(tenantId, "EDGE_RULE_CREATED", saved.getId(), actor);
        return toResponse(saved);
    }

    @Transactional
    public EdgeRuleResponse updateRule(Long tenantId, Long websiteId, Long ruleId, EdgeRuleRequest req, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        EdgeRule rule = edgeRuleRepository.findByIdAndTenantId(ruleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Edge rule not found or IDOR violation: id=" + ruleId));

        if (!rule.getWebsiteId().equals(websiteId)) {
            throw new AccessDeniedException("Edge rule does not belong to specified website");
        }

        rule.setName(req.getName());
        rule.setDescription(req.getDescription());
        rule.setPriority(req.getPriority());
        rule.setEnabled(req.isEnabled());
        rule.setPathPattern(req.getPathPattern());
        rule.setPathMatchType(req.getPathMatchType());
        rule.setHttpMethod(req.getHttpMethod());
        rule.setHeaderName(req.getHeaderName());
        rule.setHeaderPattern(req.getHeaderPattern());
        rule.setQueryParamName(req.getQueryParamName());
        rule.setQueryParamPattern(req.getQueryParamPattern());
        rule.setIpCidr(req.getIpCidr());
        rule.setGeoCountry(req.getGeoCountry());
        rule.setAction(req.getAction());
        rule.setBlockStatusCode(req.getBlockStatusCode());
        rule.setBlockResponseBody(req.getBlockResponseBody());
        rule.setRateLimitRps(req.getRateLimitRps());
        rule.setRateLimitBurst(req.getRateLimitBurst());
        rule.setTransformAddHeadersJson(req.getTransformAddHeadersJson());
        rule.setTransformRemoveHeaders(req.getTransformRemoveHeaders());
        rule.setTransformRewritePath(req.getTransformRewritePath());

        EdgeRule updated = edgeRuleRepository.save(rule);
        activeRulesCache.remove(websiteId);

        logAudit(tenantId, "EDGE_RULE_UPDATED", updated.getId(), actor);
        return toResponse(updated);
    }

    @Transactional
    public void deleteRule(Long tenantId, Long websiteId, Long ruleId, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        EdgeRule rule = edgeRuleRepository.findByIdAndTenantId(ruleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Edge rule not found or IDOR violation: id=" + ruleId));

        edgeRuleRepository.delete(rule);
        activeRulesCache.remove(websiteId);

        logAudit(tenantId, "EDGE_RULE_DELETED", ruleId, actor);
    }

    @Transactional
    public EdgeRuleResponse toggleRule(Long tenantId, Long websiteId, Long ruleId, String actor) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        EdgeRule rule = edgeRuleRepository.findByIdAndTenantId(ruleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Edge rule not found: id=" + ruleId));

        rule.setEnabled(!rule.isEnabled());
        EdgeRule saved = edgeRuleRepository.save(rule);
        activeRulesCache.remove(websiteId);

        logAudit(tenantId, "EDGE_RULE_TOGGLED", ruleId, actor);
        return toResponse(saved);
    }

    public BotStatsResponse getBotStats(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        validateWebsiteOwnership(tenantId, websiteId);

        long total = totalEvaluated.get();
        long blocked = totalBlocked.get();
        double pct = total > 0 ? (blocked * 100.0) / total : 0.0;

        Map<String, Long> topSignatures = new HashMap<>();
        botSignatureHits.forEach((k, v) -> topSignatures.put(k, v.get()));

        Map<String, Long> topRules = new HashMap<>();
        ruleHitMap.forEach((k, v) -> topRules.put(k, v.get()));

        return BotStatsResponse.builder()
            .totalEvaluatedRequests(total)
            .blockedBotRequests(blocked)
            .challengedRequests(totalChallenged.get())
            .rateLimitedRequests(totalRateLimited.get())
            .botTrafficPercentage(Math.round(pct * 10.0) / 10.0)
            .topDetectedBotSignatures(topSignatures)
            .topTriggeredRules(topRules)
            .build();
    }

    private void validateWebsiteOwnership(Long tenantId, Long websiteId) {
        websiteRepository.findById(websiteId).ifPresent(w -> {
            if (!w.getTenant().getId().equals(tenantId)) {
                throw new AccessDeniedException("Website does not belong to specified tenant");
            }
        });
    }

    private void logAudit(Long tenantId, String action, Long ruleId, String actor) {
        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.SECURITY,
                action,
                actor != null ? actor : "system@smartlb.ai",
                "ADMIN",
                null,
                tenantId,
                "EDGE_RULE",
                String.valueOf(ruleId),
                AuditStatus.SUCCESS,
                Map.of("ruleId", ruleId, "action", action),
                "127.0.0.1",
                null
            );
        }
    }

    private EdgeRuleResponse toResponse(EdgeRule r) {
        return EdgeRuleResponse.builder()
            .id(r.getId())
            .tenantId(r.getTenantId())
            .websiteId(r.getWebsiteId())
            .name(r.getName())
            .description(r.getDescription())
            .priority(r.getPriority())
            .enabled(r.isEnabled())
            .pathPattern(r.getPathPattern())
            .pathMatchType(r.getPathMatchType())
            .httpMethod(r.getHttpMethod())
            .headerName(r.getHeaderName())
            .headerPattern(r.getHeaderPattern())
            .queryParamName(r.getQueryParamName())
            .queryParamPattern(r.getQueryParamPattern())
            .ipCidr(r.getIpCidr())
            .geoCountry(r.getGeoCountry())
            .action(r.getAction())
            .blockStatusCode(r.getBlockStatusCode())
            .blockResponseBody(r.getBlockResponseBody())
            .rateLimitRps(r.getRateLimitRps())
            .rateLimitBurst(r.getRateLimitBurst())
            .transformAddHeadersJson(r.getTransformAddHeadersJson())
            .transformRemoveHeaders(r.getTransformRemoveHeaders())
            .transformRewritePath(r.getTransformRewritePath())
            .hitCount(r.getHitCount())
            .lastHitAt(r.getLastHitAt())
            .createdAt(r.getCreatedAt())
            .updatedAt(r.getUpdatedAt())
            .build();
    }

    public void clearCache() {
        activeRulesCache.clear();
    }
}
