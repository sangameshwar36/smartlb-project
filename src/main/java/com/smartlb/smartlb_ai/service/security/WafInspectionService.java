package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.dto.security.WafInspectionResult;
import com.smartlb.smartlb_ai.entity.WafSecurityRule;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.enums.WafActionMode;
import com.smartlb.smartlb_ai.enums.WafRuleType;
import com.smartlb.smartlb_ai.repository.WafSecurityRuleRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Web Application Firewall (WAF) Request Inspection Engine.
 * Defends against OWASP Top 10 web injection vectors including SQL Injection (SQLi),
 * Cross-Site Scripting (XSS), Path Traversal, and Command Injection.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WafInspectionService {

    private final WafSecurityRuleRepository wafRuleRepository;

    private static class CompiledRule {
        final String ruleId;
        final WafRuleType ruleType;
        final Pattern pattern;
        final WafActionMode actionMode;
        final ThreatSeverity severity;
        final String description;

        CompiledRule(String ruleId, WafRuleType ruleType, Pattern pattern, WafActionMode actionMode, ThreatSeverity severity, String description) {
            this.ruleId = ruleId;
            this.ruleType = ruleType;
            this.pattern = pattern;
            this.actionMode = actionMode;
            this.severity = severity;
            this.description = description;
        }
    }

    private final List<CompiledRule> activeRules = new ArrayList<>();
    private final ConcurrentHashMap<String, Long> ruleInterceptionsCount = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        // Initialize Core Rule Set (CRS) baseline in memory
        initDefaultRule(
            "CRS-942100", WafRuleType.SQL_INJECTION,
            "(?i)(\\b(union(\\s+all)?\\s+select|select\\s+.*\\s+from|insert\\s+into|delete\\s+from|drop\\s+table|alter\\s+table|exec(\\s+|\\()|sp_executesql)\\b)",
            WafActionMode.BLOCKING, ThreatSeverity.CRITICAL, "SQL Injection: Standard SQL DDL/DML keywords"
        );
        initDefaultRule(
            "CRS-942120", WafRuleType.SQL_INJECTION,
            "(?i)('\\s*or\\s+['\"0-9a-zA-Z]+=['\"0-9a-zA-Z]+|'\\s*or\\s+1=1|--\\s*$|/\\*.*\\*/)",
            WafActionMode.BLOCKING, ThreatSeverity.HIGH, "SQL Injection: Boolean-based tautology or comment bypass"
        );
        initDefaultRule(
            "CRS-941100", WafRuleType.CROSS_SITE_SCRIPTING,
            "(?i)(<\\s*script[^>]*>|javascript\\s*:|<\\s*img[^>]+src\\s*=\\s*['\"]?\\s*javascript|<\\s*iframe|onload\\s*=|onerror\\s*=)",
            WafActionMode.BLOCKING, ThreatSeverity.HIGH, "XSS: Inline script tags, event handlers, or pseudo-protocol"
        );
        initDefaultRule(
            "CRS-930100", WafRuleType.PATH_TRAVERSAL,
            "(?i)(\\.\\.[\\/\\\\]|\\.\\.%2f|%2e%2e%2f|%2e%2e\\/|/etc/passwd|/etc/shadow|c:\\\\windows)",
            WafActionMode.BLOCKING, ThreatSeverity.HIGH, "Path Traversal: Dot-dot-slash sequence or sensitive system paths"
        );
        initDefaultRule(
            "CRS-932100", WafRuleType.COMMAND_INJECTION,
            "(?i)(;\\s*(cat|ls|sh|bash|curl|wget|nc|powershell|cmd\\.exe)\\b|\\|\\s*(bash|sh)|`.*`)",
            WafActionMode.BLOCKING, ThreatSeverity.CRITICAL, "OS Command Injection: Chained shell operators or execution backticks"
        );

        // Load any customized database rules
        try {
            List<WafSecurityRule> dbRules = wafRuleRepository.findByEnabledTrue();
            for (WafSecurityRule r : dbRules) {
                try {
                    Pattern compiled = Pattern.compile(r.getPatternRegex());
                    activeRules.add(new CompiledRule(r.getRuleId(), r.getRuleType(), compiled, r.getActionMode(), r.getSeverity(), r.getDescription()));
                } catch (Exception ex) {
                    log.warn("Invalid regex pattern in WAF rule {}: {}", r.getRuleId(), ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.info("WAF rule repository initialized with default memory rules: {}", ex.getMessage());
        }
    }

    private void initDefaultRule(String ruleId, WafRuleType type, String regex, WafActionMode mode, ThreatSeverity severity, String desc) {
        Pattern p = Pattern.compile(regex);
        activeRules.add(new CompiledRule(ruleId, type, p, mode, severity, desc));
    }

    /**
     * Inspect incoming HTTP request target and parameters for malicious attack patterns.
     *
     * @param uri request path
     * @param queryString query string
     * @param headers map of request headers
     * @param body optional payload body
     * @return WafInspectionResult indicating pass, detect, or block
     */
    public WafInspectionResult inspectRequest(String uri, String queryString, Map<String, String> headers, String body) {
        StringBuilder inspectBuffer = new StringBuilder();
        if (uri != null) inspectBuffer.append(uri).append(" ");
        if (queryString != null) inspectBuffer.append(queryString).append(" ");
        if (body != null && !body.isBlank()) inspectBuffer.append(body).append(" ");

        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                String key = entry.getKey().toLowerCase();
                // Avoid inspecting sensitive auth tokens
                if (!key.contains("authorization") && !key.contains("cookie") && !key.contains("key")) {
                    inspectBuffer.append(entry.getValue()).append(" ");
                }
            }
        }

        String targetPayload = inspectBuffer.toString();

        for (CompiledRule rule : activeRules) {
            if (rule.actionMode == WafActionMode.DISABLED) {
                continue;
            }

            Matcher matcher = rule.pattern.matcher(targetPayload);
            if (matcher.find()) {
                String matchedStr = matcher.group();
                String evidence = matchedStr.length() > 50 ? matchedStr.substring(0, 50) + "..." : matchedStr;

                ruleInterceptionsCount.compute(rule.ruleId, (k, v) -> v == null ? 1L : v + 1L);

                if (rule.actionMode == WafActionMode.BLOCKING) {
                    log.warn("WAF BLOCK [{} - {}]: Matched pattern '{}' in request", rule.ruleId, rule.ruleType, evidence);
                    return WafInspectionResult.blocked(rule.ruleId, rule.ruleType, rule.pattern.pattern(), evidence);
                } else {
                    log.info("WAF DETECT [{} - {}]: Matched pattern '{}' (Detection Mode)", rule.ruleId, rule.ruleType, evidence);
                    return WafInspectionResult.detected(rule.ruleId, rule.ruleType, rule.pattern.pattern(), evidence);
                }
            }
        }

        return WafInspectionResult.clean();
    }

    public Map<String, Long> getInterceptionStats() {
        return new HashMap<>(ruleInterceptionsCount);
    }
}

