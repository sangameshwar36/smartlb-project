package com.smartlb.smartlb_ai.service.domain;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Decides whether a domain needs an ownership check and performs the DNS TXT challenge.
 *
 * <p>Tenants prove they control a domain by publishing
 * {@code <challengePrefix>.<domain> TXT "<token>"}. Until that record is seen, the
 * reverse proxy will not route traffic for the domain, so registering someone else's
 * domain (e.g. {@code google.com}) has no effect beyond a pending entry.
 */
@Component
@Slf4j
public class DomainOwnershipVerifier {

    public static final String TOKEN_PREFIX = "smartlb-domain-verify=";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SmartLbProperties properties;
    private final DnsTxtResolver dnsTxtResolver;

    public DomainOwnershipVerifier(SmartLbProperties properties, DnsTxtResolver dnsTxtResolver) {
        this.properties = properties;
        this.dnsTxtResolver = dnsTxtResolver;
    }

    /**
     * Whether a newly registered domain must pass the DNS challenge before it receives traffic.
     * False when verification is disabled or the domain is under an exempt (reserved) suffix.
     */
    public boolean requiresVerification(String domain) {
        if (!settings().isEnabled()) {
            return false;
        }
        return !isExempt(domain);
    }

    /**
     * Whether the domain is a reserved test/local name that nobody can own publicly.
     */
    public boolean isExempt(String domain) {
        String normalized = normalize(domain);
        if (normalized.isEmpty()) {
            return false;
        }
        List<String> suffixes = settings().getExemptSuffixes();
        if (suffixes == null) {
            return false;
        }
        for (String rawSuffix : suffixes) {
            if (rawSuffix == null || rawSuffix.isBlank()) {
                continue;
            }
            String suffix = normalize(rawSuffix);
            while (suffix.startsWith(".")) {
                suffix = suffix.substring(1);
            }
            if (normalized.equals(suffix) || normalized.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Generate a fresh, unguessable challenge token.
     */
    public String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return TOKEN_PREFIX + HexFormat.of().formatHex(bytes);
    }

    /**
     * DNS name where the tenant must publish the token.
     */
    public String challengeRecordName(String domain) {
        return settings().getChallengePrefix() + "." + normalize(domain);
    }

    /**
     * Check public DNS for the challenge TXT record.
     *
     * @return true only when a TXT value at the challenge name equals {@code expectedToken}
     */
    public boolean isTokenPublished(String domain, String expectedToken) {
        if (expectedToken == null || expectedToken.isBlank()) {
            return false;
        }
        String recordName = challengeRecordName(domain);
        List<String> values;
        try {
            values = dnsTxtResolver.lookupTxt(recordName, settings().getDnsTimeoutMs());
        } catch (RuntimeException e) {
            log.warn("DNS TXT lookup failed for {}: {}", recordName, e.getMessage());
            return false;
        }
        if (values == null) {
            return false;
        }
        String expected = expectedToken.trim();
        for (String value : values) {
            if (value != null && value.trim().equals(expected)) {
                return true;
            }
        }
        return false;
    }

    private SmartLbProperties.DomainVerificationProperties settings() {
        SmartLbProperties.DomainVerificationProperties dv = properties.getDomainVerification();
        return dv != null ? dv : new SmartLbProperties.DomainVerificationProperties();
    }

    private static String normalize(String domain) {
        if (domain == null) {
            return "";
        }
        String d = domain.trim().toLowerCase(Locale.ROOT);
        while (d.endsWith(".")) {
            d = d.substring(0, d.length() - 1);
        }
        return d;
    }
}
