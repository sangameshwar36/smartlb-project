package com.smartlb.smartlb_ai.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * Validates domain format in-memory without network calls.
 */
public class ValidDomainValidator implements ConstraintValidator<ValidDomain, String> {

    // RFC compliant domain pattern with at least one dot (domain + TLD)
    private static final Pattern DOMAIN_PATTERN = Pattern.compile(
        "^(?i)[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$"
    );

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (!StringUtils.hasText(value)) {
            return false;
        }

        String domain = value.trim();

        if (domain.length() < 3 || domain.length() > 253) {
            return false;
        }

        if (domain.contains("://") || domain.contains("/") || domain.contains(":") || domain.contains("?") || domain.contains("#") || domain.contains("@")) {
            return false;
        }

        return DOMAIN_PATTERN.matcher(domain).matches();
    }
}
