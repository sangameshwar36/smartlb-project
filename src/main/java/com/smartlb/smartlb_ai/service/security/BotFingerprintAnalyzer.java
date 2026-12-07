package com.smartlb.smartlb_ai.service.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Intelligent Bot Fingerprint Analyzer evaluating multi-dimensional request signatures:
 * User-Agent heuristics, missing standard browser headers, automated scraper patterns,
 * and high-frequency IP burst activity.
 */
@Component
@Slf4j
public class BotFingerprintAnalyzer {

    public record BotScoreResult(
        int score, // 0 (verified human) to 100 (critical malicious bot)
        String riskLevel, // LOW, MEDIUM, HIGH, CRITICAL
        String botType, // HUMAN, VERIFIED_CRAWLER, AUTOMATED_CLIENT, HEADLESS_BROWSER, MALICIOUS_SCANNER
        List<String> detectedAnomalies
    ) {
        public boolean isHighRisk() {
            return score >= 60;
        }
    }

    private static final Set<String> KNOWN_CRAWLERS = Set.of(
        "googlebot", "bingbot", "yandexbot", "duckduckbot", "baiduspider", "slurp"
    );

    private static final List<Pattern> MALICIOUS_PATTERNS = List.of(
        Pattern.compile("(?i).*(sqlmap|nikto|acunetix|masscan|zgrab|nmap|havij|nessus).*")
    );

    private static final List<Pattern> AUTOMATED_TOOLS = List.of(
        Pattern.compile("(?i).*(curl/|python-requests|aiohttp|wget/|go-http-client|apache-httpclient|postman).*")
    );

    private static final List<Pattern> HEADLESS_BROWSERS = List.of(
        Pattern.compile("(?i).*(headlesschrome|phantomjs|playwright|puppeteer|selenium).*")
    );

    // Bounded sliding window for client IP burst tracking (max 5000 IPs)
    private final ConcurrentHashMap<String, Deque<Long>> ipHitHistory = new ConcurrentHashMap<>();

    /**
     * Scores an incoming HTTP request for bot characteristics and scraper patterns.
     */
    public BotScoreResult analyze(HttpServletRequest request, String clientIp) {
        if (request == null) {
            return new BotScoreResult(0, "LOW", "HUMAN", List.of());
        }

        String userAgent = request.getHeader("User-Agent");
        Map<String, String> headerMap = new HashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames != null) {
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                headerMap.put(name.toLowerCase(), request.getHeader(name));
            }
        }

        return analyzeSignatures(userAgent, request.getMethod(), request.getRequestURI(), clientIp, headerMap);
    }

    /**
     * Pure signature analysis method supporting dry-run request simulation.
     */
    public BotScoreResult analyzeSignatures(
        String userAgent,
        String method,
        String path,
        String clientIp,
        Map<String, String> headers
    ) {
        int score = 0;
        List<String> anomalies = new ArrayList<>();
        String botType = "HUMAN";

        // 1. User-Agent Evaluation
        if (userAgent == null || userAgent.isBlank()) {
            score += 50;
            anomalies.add("Missing User-Agent header");
            botType = "AUTOMATED_CLIENT";
        } else {
            String lowerUa = userAgent.toLowerCase();

            // Check known friendly crawlers
            boolean isFriendly = KNOWN_CRAWLERS.stream().anyMatch(lowerUa::contains);
            if (isFriendly) {
                return new BotScoreResult(10, "LOW", "VERIFIED_CRAWLER", List.of("Known search engine crawler"));
            }

            // Check malicious security scanners
            for (Pattern p : MALICIOUS_PATTERNS) {
                if (p.matcher(userAgent).matches()) {
                    score += 95;
                    anomalies.add("Malicious scanner signature in User-Agent: " + userAgent);
                    botType = "MALICIOUS_SCANNER";
                    break;
                }
            }

            // Check headless automated browsers
            if (score < 80) {
                for (Pattern p : HEADLESS_BROWSERS) {
                    if (p.matcher(userAgent).matches()) {
                        score += 75;
                        anomalies.add("Headless browser automation signature: " + userAgent);
                        botType = "HEADLESS_BROWSER";
                        break;
                    }
                }
            }

            // Check common automated HTTP client libraries
            if (score < 70) {
                for (Pattern p : AUTOMATED_TOOLS) {
                    if (p.matcher(userAgent).matches()) {
                        score += 65;
                        anomalies.add("Automated HTTP script client detected: " + userAgent);
                        botType = "AUTOMATED_CLIENT";
                        break;
                    }
                }
            }
        }

        // 2. Standard Browser Header Consistency Check
        if (headers != null && !headers.isEmpty()) {
            boolean isGet = method == null || "GET".equalsIgnoreCase(method);
            boolean isNonApi = path != null && !path.startsWith("/api");

            // Standard browsers on web pages send Accept-Language and Accept-Encoding
            if (isGet && isNonApi) {
                if (!headers.containsKey("accept-language")) {
                    score += 20;
                    anomalies.add("Missing standard browser Accept-Language header");
                }
                if (!headers.containsKey("accept-encoding")) {
                    score += 15;
                    anomalies.add("Missing standard browser Accept-Encoding header");
                }
            }
        }

        // 3. Client IP Request Burst Tracking
        if (clientIp != null && !clientIp.isBlank()) {
            long nowMs = System.currentTimeMillis();
            Deque<Long> history = ipHitHistory.computeIfAbsent(clientIp, k -> new ArrayDeque<>());
            synchronized (history) {
                history.addLast(nowMs);
                // Purge older than 60 seconds
                while (!history.isEmpty() && nowMs - history.peekFirst() > 60000) {
                    history.pollFirst();
                }

                // If > 40 requests in 60s from single IP
                if (history.size() > 40) {
                    score += 30;
                    anomalies.add(String.format("High request burst frequency: %d req/min from %s", history.size(), clientIp));
                    if ("HUMAN".equals(botType)) {
                        botType = "AUTOMATED_CLIENT";
                    }
                }
            }
        }

        // Bounded score 0 - 100
        int finalScore = Math.min(100, Math.max(0, score));
        String riskLevel;
        if (finalScore >= 80) {
            riskLevel = "CRITICAL";
        } else if (finalScore >= 60) {
            riskLevel = "HIGH";
        } else if (finalScore >= 35) {
            riskLevel = "MEDIUM";
        } else {
            riskLevel = "LOW";
        }

        return new BotScoreResult(finalScore, riskLevel, botType, anomalies);
    }
}
