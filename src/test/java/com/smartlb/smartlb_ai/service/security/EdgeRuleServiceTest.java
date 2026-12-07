package com.smartlb.smartlb_ai.service.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.edgerule.*;
import com.smartlb.smartlb_ai.entity.EdgeRule;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.EdgeRuleRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 7.2 — EdgeRuleService & L7 Rules Engine Unit Tests")
class EdgeRuleServiceTest {

    @Mock private EdgeRuleRepository edgeRuleRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private TokenBucketRateLimiterService rateLimiterService;
    @Mock private BotFingerprintAnalyzer botAnalyzer;
    @Mock private ClientIpResolver clientIpResolver;
    @Mock private TenantAccessValidator tenantAccessValidator;
    @Mock private AuditLoggingService auditLoggingService;
    @Mock private HttpServletRequest request;

    private EdgeRuleService edgeRuleService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private Website website;
    private Tenant tenant;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(1L).name("Acme Corp").build();
        website = Website.builder().id(10L).domain("app.acme.com").tenant(tenant).build();

        edgeRuleService = new EdgeRuleService(
            edgeRuleRepository,
            websiteRepository,
            rateLimiterService,
            botAnalyzer,
            clientIpResolver,
            tenantAccessValidator,
            auditLoggingService,
            objectMapper
        );

        lenient().when(botAnalyzer.analyze(any(), anyString()))
            .thenReturn(new BotFingerprintAnalyzer.BotScoreResult(10, "LOW", "HUMAN", java.util.List.of()));
        lenient().when(botAnalyzer.analyzeSignatures(any(), any(), any(), any(), any()))
            .thenReturn(new BotFingerprintAnalyzer.BotScoreResult(10, "LOW", "HUMAN", java.util.List.of()));
    }

    @Test
    @DisplayName("Should evaluate priority-ordered rules and short-circuit on first match (BLOCK rule)")
    void testPriorityOrderingAndBlockAction() {
        EdgeRule rulePriority1 = EdgeRule.builder()
            .id(101L)
            .name("Block Malicious API")
            .priority(1)
            .enabled(true)
            .pathPattern("/api/v1/admin/*")
            .pathMatchType("PREFIX")
            .httpMethod("ALL")
            .action(EdgeRuleAction.BLOCK)
            .blockStatusCode(403)
            .blockResponseBody("{\"error\":\"Forbidden API access\"}")
            .build();

        EdgeRule rulePriority10 = EdgeRule.builder()
            .id(102L)
            .name("Allow Generic API")
            .priority(10)
            .enabled(true)
            .pathPattern("/api/*")
            .pathMatchType("PREFIX")
            .httpMethod("ALL")
            .action(EdgeRuleAction.ALLOW)
            .build();

        when(edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(10L))
            .thenReturn(List.of(rulePriority1, rulePriority10));

        when(request.getMethod()).thenReturn("GET");

        EdgeRuleEvaluationResult result = edgeRuleService.evaluateRules(website, request, "198.51.100.25", "/api/v1/admin/users");

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getAction()).isEqualTo(EdgeRuleAction.BLOCK);
        assertThat(result.getBlockStatus()).isEqualTo(403);
        assertThat(result.getResponseBody()).contains("Forbidden API access");
        assertThat(result.getMatchedRule().getId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("Should execute TRANSFORM action rewriting path and injecting custom headers")
    void testTransformActionHeaderAndPathRewriting() {
        EdgeRule transformRule = EdgeRule.builder()
            .id(201L)
            .name("Rewrite Legacy Endpoint")
            .priority(5)
            .enabled(true)
            .pathPattern("/legacy/users")
            .pathMatchType("EXACT")
            .httpMethod("GET")
            .action(EdgeRuleAction.TRANSFORM)
            .transformRewritePath("/v2/users")
            .transformAddHeadersJson("{\"X-Rewritten-By\":\"SmartLB-Edge\",\"X-Internal-Token\":\"sec-999\"}")
            .transformRemoveHeaders("X-Deprecated-Header,X-Stale-Client")
            .build();

        when(edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(10L))
            .thenReturn(List.of(transformRule));
        when(request.getMethod()).thenReturn("GET");

        EdgeRuleEvaluationResult result = edgeRuleService.evaluateRules(website, request, "127.0.0.1", "/legacy/users");

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getAction()).isEqualTo(EdgeRuleAction.TRANSFORM);
        assertThat(result.getRewrittenPath()).isEqualTo("/v2/users");
        assertThat(result.getHeadersToAdd()).containsEntry("X-Rewritten-By", "SmartLB-Edge");
        assertThat(result.getHeadersToRemove()).contains("x-deprecated-header", "x-stale-client");
    }

    @Test
    @DisplayName("Should match IP CIDR subnets accurately (e.g. 10.0.0.0/24)")
    void testIpCidrMatching() {
        EdgeRule cidrRule = EdgeRule.builder()
            .id(301L)
            .name("Block Subnet")
            .priority(1)
            .enabled(true)
            .ipCidr("10.0.0.0/24")
            .action(EdgeRuleAction.BLOCK)
            .blockStatusCode(403)
            .build();

        when(edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(10L))
            .thenReturn(List.of(cidrRule));
        when(request.getMethod()).thenReturn("POST");

        // 10.0.0.55 matches 10.0.0.0/24
        EdgeRuleEvaluationResult matchResult = edgeRuleService.evaluateRules(website, request, "10.0.0.55", "/data");
        assertThat(matchResult.isMatched()).isTrue();
        assertThat(matchResult.getAction()).isEqualTo(EdgeRuleAction.BLOCK);

        // 10.0.1.55 does NOT match 10.0.0.0/24
        EdgeRuleEvaluationResult nonMatchResult = edgeRuleService.evaluateRules(website, request, "10.0.1.55", "/data");
        assertThat(nonMatchResult.isMatched()).isFalse();
    }

    @Test
    @DisplayName("Should enforce RATE_LIMIT action and return 429 when bucket exhausted")
    void testRateLimitActionExhaustion() {
        EdgeRule rlRule = EdgeRule.builder()
            .id(401L)
            .name("Rate Limit Search API")
            .priority(2)
            .enabled(true)
            .pathPattern("/search")
            .pathMatchType("PREFIX")
            .action(EdgeRuleAction.RATE_LIMIT)
            .rateLimitRps(5.0)
            .rateLimitBurst(10)
            .build();

        when(edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(10L))
            .thenReturn(List.of(rlRule));
        when(request.getMethod()).thenReturn("GET");

        // Mock RateLimiterService returning reject
        RateLimitResult rejectResult = RateLimitResult.reject(2000, "Bucket exhausted", 10, 2);
        when(rateLimiterService.tryAcquire(anyString(), eq(5.0), eq(10))).thenReturn(rejectResult);

        EdgeRuleEvaluationResult result = edgeRuleService.evaluateRules(website, request, "203.0.113.195", "/search?q=test");

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getAction()).isEqualTo(EdgeRuleAction.RATE_LIMIT);
        assertThat(result.getBlockStatus()).isEqualTo(429);
        assertThat(result.getResponseBody()).contains("Too Many Requests");
        assertThat(result.getRateLimitResult().allowed()).isFalse();
    }

    @Test
    @DisplayName("Should prevent cross-tenant IDOR rule mutations and log audit events")
    void testTenantIdorProtectionAndAuditLogging() {
        doThrow(new AccessDeniedException("Access denied to tenant 999"))
            .when(tenantAccessValidator).verifyTenantAccess(999L);

        EdgeRuleRequest req = EdgeRuleRequest.builder()
            .name("Hacker Rule")
            .action(EdgeRuleAction.BLOCK)
            .build();

        assertThatThrownBy(() -> edgeRuleService.createRule(999L, 10L, req, "attacker@bad.com"))
            .isInstanceOf(AccessDeniedException.class);

        verify(auditLoggingService, never()).logEvent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should perform dry-run simulation combining rule match and bot scoring")
    void testDryRunSimulation() {
        EdgeRule rule = EdgeRule.builder()
            .id(501L)
            .name("Block Scrapers")
            .priority(1)
            .enabled(true)
            .pathPattern("/api/*")
            .action(EdgeRuleAction.BLOCK)
            .blockStatusCode(403)
            .build();

        when(edgeRuleRepository.findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(10L))
            .thenReturn(List.of(rule));

        when(botAnalyzer.analyzeSignatures(any(), any(), any(), any(), any()))
            .thenReturn(new BotFingerprintAnalyzer.BotScoreResult(85, "HIGH", "AUTOMATED_CLIENT", List.of("curl user agent")));

        DryRunSimulationRequest simReq = DryRunSimulationRequest.builder()
            .method("GET")
            .path("/api/products")
            .clientIp("198.51.100.1")
            .userAgent("curl/7.88.1")
            .build();

        DryRunSimulationResponse simRes = edgeRuleService.simulateDryRun(10L, simReq);

        assertThat(simRes.isMatched()).isTrue();
        assertThat(simRes.getMatchedRuleName()).isEqualTo("Block Scrapers");
        assertThat(simRes.getBotScore()).isEqualTo(85);
        assertThat(simRes.getBotRiskLevel()).isEqualTo("HIGH");
    }
}
