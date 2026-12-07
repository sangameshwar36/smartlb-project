package com.smartlb.smartlb_ai.service.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Phase 7.2 — BotFingerprintAnalyzer Unit Tests")
class BotFingerprintAnalyzerTest {

    private BotFingerprintAnalyzer analyzer;

    @BeforeEach
    void setUp() {
        analyzer = new BotFingerprintAnalyzer();
    }

    @Test
    @DisplayName("Should flag malicious scanners (sqlmap/nikto) with CRITICAL score (>=95)")
    void testMaliciousScanners() {
        BotFingerprintAnalyzer.BotScoreResult res = analyzer.analyzeSignatures(
            "sqlmap/1.6.12#stable (https://sqlmap.org)",
            "GET",
            "/api/users",
            "198.51.100.4",
            Map.of()
        );

        assertThat(res.score()).isGreaterThanOrEqualTo(95);
        assertThat(res.riskLevel()).isEqualTo("CRITICAL");
        assertThat(res.botType()).isEqualTo("MALICIOUS_SCANNER");
    }

    @Test
    @DisplayName("Should detect automated script clients (curl, python-requests) with HIGH score (>=65)")
    void testAutomatedClients() {
        BotFingerprintAnalyzer.BotScoreResult res = analyzer.analyzeSignatures(
            "python-requests/2.31.0",
            "POST",
            "/api/login",
            "198.51.100.5",
            Map.of()
        );

        assertThat(res.score()).isGreaterThanOrEqualTo(65);
        assertThat(res.riskLevel()).isIn("HIGH", "CRITICAL");
        assertThat(res.botType()).isEqualTo("AUTOMATED_CLIENT");
    }

    @Test
    @DisplayName("Should identify headless browsers (HeadlessChrome, Puppeteer) with score >= 75")
    void testHeadlessBrowsers() {
        BotFingerprintAnalyzer.BotScoreResult res = analyzer.analyzeSignatures(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) HeadlessChrome/119.0.0.0 Safari/537.36",
            "GET",
            "/dashboard",
            "198.51.100.6",
            Map.of()
        );

        assertThat(res.score()).isGreaterThanOrEqualTo(75);
        assertThat(res.riskLevel()).isIn("HIGH", "CRITICAL");
        assertThat(res.botType()).isEqualTo("HEADLESS_BROWSER");
    }

    @Test
    @DisplayName("Should recognize friendly crawlers (Googlebot) as LOW risk VERIFIED_CRAWLER")
    void testFriendlyCrawlers() {
        BotFingerprintAnalyzer.BotScoreResult res = analyzer.analyzeSignatures(
            "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
            "GET",
            "/articles",
            "66.249.66.1",
            Map.of()
        );

        assertThat(res.score()).isLessThanOrEqualTo(15);
        assertThat(res.riskLevel()).isEqualTo("LOW");
        assertThat(res.botType()).isEqualTo("VERIFIED_CRAWLER");
    }

    @Test
    @DisplayName("Should assign LOW score to legitimate browser User-Agent with standard headers")
    void testLegitimateBrowser() {
        BotFingerprintAnalyzer.BotScoreResult res = analyzer.analyzeSignatures(
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "GET",
            "/home",
            "198.51.100.10",
            Map.of(
                "accept-language", "en-US,en;q=0.9",
                "accept-encoding", "gzip, deflate, br"
            )
        );

        assertThat(res.score()).isLessThan(30);
        assertThat(res.riskLevel()).isEqualTo("LOW");
        assertThat(res.botType()).isEqualTo("HUMAN");
    }
}
