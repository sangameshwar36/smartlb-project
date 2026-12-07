package com.smartlb.smartlb_ai.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * Validates that a string is a valid backend server host:
 * either a valid IPv4 address or an RFC 1123 compliant hostname.
 *
 * <p>Rejects URL schemes, ports, path segments, and SSRF-prone formats.
 * Performs zero network lookups.
 */
@Documented
@Constraint(validatedBy = ValidHostValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidHost {

    String message() default "Host must be a valid IPv4 address or hostname without scheme, port, or path";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
