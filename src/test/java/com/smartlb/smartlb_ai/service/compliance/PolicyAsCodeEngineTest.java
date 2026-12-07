package com.smartlb.smartlb_ai.service.compliance;

import com.smartlb.smartlb_ai.dto.compliance.PolicyEvaluationRequest;
import com.smartlb.smartlb_ai.dto.compliance.PolicyEvaluationResult;
import com.smartlb.smartlb_ai.dto.iac.DeclarativeManifestDto;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PolicyAsCodeEngine Guardrail Tests")
class PolicyAsCodeEngineTest {

    private PolicyAsCodeEngine policyEngine;

    @BeforeEach
    void setUp() {
        policyEngine = new PolicyAsCodeEngine();
    }

    @Test
    @DisplayName("evaluate() flags plain HTTP domain when requireTls13 is enabled")
    void testRequireTls13Violation() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Insecure App")
                        .domain("http://insecure.acme.com")
                        .build()
                ))
                .build())
            .build();

        PolicyEvaluationRequest req = new PolicyEvaluationRequest(false, true, false, false, manifest);
        PolicyEvaluationResult result = policyEngine.evaluate(req);

        assertThat(result.allowed()).isFalse();
        assertThat(result.violations()).anyMatch(v -> v.contains("TLS 1.3"));
    }

    @Test
    @DisplayName("evaluate() blocks plaintext port 80 upstreams under Strict PCI-DSS mode")
    void testBlockPlaintextPort80InPciMode() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Checkout App")
                        .domain("checkout.acme.com")
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("be-1")
                                .host("10.0.1.5")
                                .port(80) // Insecure in PCI-DSS mode
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        PolicyEvaluationRequest req = new PolicyEvaluationRequest(true, true, false, false, manifest);
        PolicyEvaluationResult result = policyEngine.evaluate(req);

        assertThat(result.allowed()).isFalse();
        assertThat(result.violations()).anyMatch(v -> v.contains("Plaintext HTTP backend target") && v.contains("PCI-DSS"));
    }

    @Test
    @DisplayName("evaluate() flags website lacking rate-limit edge rule when requireRateLimitRule is active")
    void testRequireRateLimitRule() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("API Gateway")
                        .domain("api.acme.com")
                        .edgeRules(List.of()) // No rate limit rule
                        .build()
                ))
                .build())
            .build();

        PolicyEvaluationRequest req = new PolicyEvaluationRequest(false, false, true, false, manifest);
        PolicyEvaluationResult result = policyEngine.evaluate(req);

        assertThat(result.allowed()).isFalse();
        assertThat(result.violations()).anyMatch(v -> v.contains("RATE_LIMIT or CHALLENGE"));
    }

    @Test
    @DisplayName("evaluate() approves compliant manifest with TLS 1.3, rate limiting, and encrypted backends")
    void testCompliantManifestPasses() {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Secure API")
                        .domain("api.acme.com")
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("be-tls")
                                .host("10.0.1.10")
                                .port(8443) // Secure TLS port
                                .build()
                        ))
                        .edgeRules(List.of(
                            DeclarativeManifestDto.EdgeRuleSpecDto.builder()
                                .name("Global Rate Limiter")
                                .pathPattern("/api/*")
                                .action("RATE_LIMIT")
                                .priority(1)
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        PolicyEvaluationRequest req = new PolicyEvaluationRequest(true, true, true, true, manifest);
        PolicyEvaluationResult result = policyEngine.evaluate(req);

        assertThat(result.allowed()).isTrue();
        assertThat(result.violations()).isEmpty();
    }

    @Test
    @DisplayName("validateManifestForApply() throws BadRequestException when tenant guardrail violated")
    void testValidateManifestForApplyThrows() {
        Long tenantId = 99L;
        policyEngine.setStrictPciMode(tenantId, true);

        DeclarativeManifestDto nonCompliant = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Payments")
                        .domain("pay.acme.com")
                        .backends(List.of(
                            DeclarativeManifestDto.BackendSpecDto.builder()
                                .name("insecure-be")
                                .host("10.0.0.1")
                                .port(80)
                                .build()
                        ))
                        .build()
                ))
                .build())
            .build();

        assertThatThrownBy(() -> policyEngine.validateManifestForApply(tenantId, nonCompliant))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("Policy-as-Code Guardrail Violation");
    }
}
