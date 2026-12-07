package com.smartlb.smartlb_ai.service.domain;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DomainOwnershipVerifier Unit Tests")
class DomainOwnershipVerifierTest {

    private SmartLbProperties properties;
    private Map<String, List<String>> dns;
    private DomainOwnershipVerifier verifier;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        dns = new HashMap<>();
        verifier = new DomainOwnershipVerifier(properties, (name, timeoutMs) -> dns.getOrDefault(name, List.of()));
    }

    @Test
    @DisplayName("Public domains such as google.com and sap.com require verification")
    void publicDomainsRequireVerification() {
        assertThat(verifier.requiresVerification("google.com")).isTrue();
        assertThat(verifier.requiresVerification("www.sap.com")).isTrue();
        assertThat(verifier.requiresVerification("shop.acme.com")).isTrue();
    }

    @Test
    @DisplayName("Reserved test and local names are exempt")
    void reservedNamesAreExempt() {
        assertThat(verifier.requiresVerification("localhost")).isFalse();
        assertThat(verifier.requiresVerification("demo.local")).isFalse();
        assertThat(verifier.requiresVerification("api.smartlb.test")).isFalse();
        assertThat(verifier.requiresVerification("app.example.com")).isFalse();
        assertThat(verifier.requiresVerification("Example.COM.")).isFalse();
    }

    @Test
    @DisplayName("Exemption matches whole labels only")
    void exemptionMatchesWholeLabels() {
        // "notexample.com" and "mytest" must not ride on the "example.com" / "test" exemptions
        assertThat(verifier.requiresVerification("notexample.com")).isTrue();
        assertThat(verifier.requiresVerification("mytest")).isTrue();
        assertThat(verifier.requiresVerification("example.com.evil.io")).isTrue();
    }

    @Test
    @DisplayName("Disabling verification lets every domain through")
    void disabledVerification() {
        properties.getDomainVerification().setEnabled(false);
        assertThat(verifier.requiresVerification("google.com")).isFalse();
    }

    @Test
    @DisplayName("Tokens are prefixed and unique")
    void tokensAreUnique() {
        String a = verifier.newToken();
        String b = verifier.newToken();
        assertThat(a).startsWith(DomainOwnershipVerifier.TOKEN_PREFIX).hasSizeGreaterThan(40);
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    @DisplayName("Token check requires an exact TXT match at the challenge name")
    void tokenPublishedCheck() {
        String token = verifier.newToken();
        assertThat(verifier.challengeRecordName("Shop.Acme.com")).isEqualTo("_smartlb-challenge.shop.acme.com");

        assertThat(verifier.isTokenPublished("shop.acme.com", token)).isFalse();

        dns.put("_smartlb-challenge.shop.acme.com", List.of(token + "x"));
        assertThat(verifier.isTokenPublished("shop.acme.com", token)).isFalse();

        // Token at the apex instead of the challenge name does not count
        dns.put("shop.acme.com", List.of(token));
        assertThat(verifier.isTokenPublished("shop.acme.com", token)).isFalse();

        dns.put("_smartlb-challenge.shop.acme.com", List.of("v=spf1 -all", " " + token + " "));
        assertThat(verifier.isTokenPublished("shop.acme.com", token)).isTrue();

        assertThat(verifier.isTokenPublished("shop.acme.com", null)).isFalse();
        assertThat(verifier.isTokenPublished("shop.acme.com", "  ")).isFalse();
    }

    @Test
    @DisplayName("Resolver failures are treated as not verified")
    void resolverFailureIsNotVerified() {
        DomainOwnershipVerifier failing = new DomainOwnershipVerifier(properties, (name, timeoutMs) -> {
            throw new IllegalStateException("resolver down");
        });
        assertThat(failing.isTokenPublished("shop.acme.com", "smartlb-domain-verify=x")).isFalse();
    }

    @Test
    @DisplayName("JNDI TXT values are unquoted and multi-string records joined")
    void unquoteTxt() {
        assertThat(JndiDnsTxtResolver.unquote("\"smartlb-domain-verify=abc\"")).isEqualTo("smartlb-domain-verify=abc");
        assertThat(JndiDnsTxtResolver.unquote("\"part1\" \"part2\"")).isEqualTo("part1part2");
        assertThat(JndiDnsTxtResolver.unquote("plain-value")).isEqualTo("plain-value");
    }
}
