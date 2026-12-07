package com.smartlb.smartlb_ai.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * Validates host syntax in-memory without performing any DNS lookups or outbound network requests.
 */
public class ValidHostValidator implements ConstraintValidator<ValidHost, String> {

    // IPv4 dotted-decimal: 0-255 in each octet
    private static final String IPV4_OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern IPV4_PATTERN = Pattern.compile(
        "^" + IPV4_OCTET + "\\." + IPV4_OCTET + "\\." + IPV4_OCTET + "\\." + IPV4_OCTET + "$"
    );

    // RFC 1123 Hostname: labels separated by dots, each label alphanumeric or hyphen (not leading/trailing)
    private static final Pattern HOSTNAME_PATTERN = Pattern.compile(
        "^(?i)[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*$"
    );

    @Override
    public boolean isValid(String value, jakarta.validation.ConstraintValidatorContext context) {
        if (!StringUtils.hasText(value)) {
            return false;
        }

        String host = value.trim();

        // Reject if scheme detected (e.g. http://, https://, tcp://, ws://)
        if (host.contains("://") || host.contains("/") || host.contains("\\") || host.contains("?") || host.contains("#") || host.contains("@")) {
            return false;
        }

        // Reject if port delimiter is embedded (port must be provided separately)
        if (host.contains(":")) {
            return false;
        }

        // Host length limit per RFC 1035 / RFC 1123
        if (host.length() > 253) {
            return false;
        }

        // If the string contains only digits and dots, it is an IP address format
        if (host.matches("^[0-9.]+$")) {
            return IPV4_PATTERN.matcher(host).matches();
        }

        // Check if valid RFC hostname
        return HOSTNAME_PATTERN.matcher(host).matches();
    }
}
