package com.smartlb.smartlb_ai.service.observability;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility for masking sensitive tokens, keys, passwords, and secrets from structured logs and traces.
 */
public final class LogRedactionHelper {

    private LogRedactionHelper() {}

    private static final Pattern API_KEY_PATTERN = Pattern.compile("slb_live_[a-zA-Z0-9]{24,64}");
    private static final Pattern WEBHOOK_SECRET_PATTERN = Pattern.compile("whsec_[a-zA-Z0-9]{24,64}");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[a-zA-Z0-9-_]+\\.eyJ[a-zA-Z0-9-_]+\\.[a-zA-Z0-9-_]+");
    private static final Pattern PASSWORD_JSON_PATTERN = Pattern.compile("(?i)(\"password\"\\s*:\\s*\")[^\"]+(\")");
    private static final Pattern AUTH_HEADER_PATTERN = Pattern.compile("(?i)(authorization\\s*:\\s*bearer\\s+)[a-zA-Z0-9._-]+");
    private static final Pattern CREDIT_CARD_PATTERN = Pattern.compile("\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13})\\b");

    /**
     * Redacts known sensitive patterns from log messages and payload snippets.
     *
     * @param input Raw text
     * @return Sanitized text with redacted placeholders
     */
    public static String redact(String input) {
        if (input == null || input.isBlank()) {
            return input;
        }

        String sanitized = input;

        // Mask API keys: keep prefix 'slb_live_' and first 4 chars, mask rest
        Matcher apiKeyMatcher = API_KEY_PATTERN.matcher(sanitized);
        sanitized = apiKeyMatcher.replaceAll(match -> {
            String full = match.group();
            return full.substring(0, Math.min(13, full.length())) + "********";
        });

        // Mask Webhook secrets: 'whsec_****'
        Matcher whMatcher = WEBHOOK_SECRET_PATTERN.matcher(sanitized);
        sanitized = whMatcher.replaceAll("whsec_********");

        // Mask JWT tokens
        Matcher jwtMatcher = JWT_PATTERN.matcher(sanitized);
        sanitized = jwtMatcher.replaceAll("ey[REDACTED_JWT_TOKEN]");

        // Mask Password fields in JSON
        sanitized = PASSWORD_JSON_PATTERN.matcher(sanitized).replaceAll("$1[REDACTED_PASSWORD]$2");

        // Mask Authorization headers
        sanitized = AUTH_HEADER_PATTERN.matcher(sanitized).replaceAll("$1[REDACTED_TOKEN]");

        // Mask Credit card numbers
        sanitized = CREDIT_CARD_PATTERN.matcher(sanitized).replaceAll("[REDACTED_CARD_NUMBER]");

        return sanitized;
    }
}

