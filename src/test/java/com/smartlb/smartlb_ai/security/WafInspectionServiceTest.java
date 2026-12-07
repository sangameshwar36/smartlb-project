package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.dto.security.WafInspectionResult;
import com.smartlb.smartlb_ai.enums.WafRuleType;
import com.smartlb.smartlb_ai.repository.WafSecurityRuleRepository;
import com.smartlb.smartlb_ai.service.security.WafInspectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Web Application Firewall (WAF) Inspection Engine Tests")
class WafInspectionServiceTest {

    @Mock
    private WafSecurityRuleRepository wafRuleRepository;

    @InjectMocks
    private WafInspectionService wafInspectionService;

    @BeforeEach
    void setUp() {
        when(wafRuleRepository.findByEnabledTrue()).thenReturn(Collections.emptyList());
        wafInspectionService.init();
    }

    @Test
    @DisplayName("Should pass safe and benign request")
    void testPassCleanRequest() {
        WafInspectionResult result = wafInspectionService.inspectRequest(
                "/api/v1/websites",
                "page=0&size=10",
                Map.of("User-Agent", "Mozilla/5.0"),
                "{\"name\": \"My Store\"}"
        );

        assertThat(result.passed()).isTrue();
        assertThat(result.blocked()).isFalse();
    }

    @Test
    @DisplayName("Should detect and block SQL Injection (UNION SELECT)")
    void testBlockSqlInjectionUnionSelect() {
        WafInspectionResult result = wafInspectionService.inspectRequest(
                "/api/v1/products",
                "id=1 UNION SELECT 1,username,password FROM users--",
                Collections.emptyMap(),
                null
        );

        assertThat(result.passed()).isFalse();
        assertThat(result.blocked()).isTrue();
        assertThat(result.ruleType()).isEqualTo(WafRuleType.SQL_INJECTION);
        assertThat(result.matchedRuleId()).isEqualTo("CRS-942100");
    }

    @Test
    @DisplayName("Should detect and block Cross-Site Scripting (XSS)")
    void testBlockCrossSiteScripting() {
        WafInspectionResult result = wafInspectionService.inspectRequest(
                "/search",
                "q=<script>alert('xss')</script>",
                Collections.emptyMap(),
                null
        );

        assertThat(result.passed()).isFalse();
        assertThat(result.blocked()).isTrue();
        assertThat(result.ruleType()).isEqualTo(WafRuleType.CROSS_SITE_SCRIPTING);
    }

    @Test
    @DisplayName("Should detect and block Path Traversal directory climbing")
    void testBlockPathTraversal() {
        WafInspectionResult result = wafInspectionService.inspectRequest(
                "/files/view",
                "file=../../../../var/log/app.log",
                Collections.emptyMap(),
                null
        );

        assertThat(result.passed()).isFalse();
        assertThat(result.blocked()).isTrue();
        assertThat(result.ruleType()).isEqualTo(WafRuleType.PATH_TRAVERSAL);
    }

    @Test
    @DisplayName("Should detect and block OS Command Injection")
    void testBlockCommandInjection() {
        WafInspectionResult result = wafInspectionService.inspectRequest(
                "/ping",
                "host=127.0.0.1; ls -la",
                Collections.emptyMap(),
                null
        );

        assertThat(result.passed()).isFalse();
        assertThat(result.blocked()).isTrue();
        assertThat(result.ruleType()).isEqualTo(WafRuleType.COMMAND_INJECTION);
    }
}
