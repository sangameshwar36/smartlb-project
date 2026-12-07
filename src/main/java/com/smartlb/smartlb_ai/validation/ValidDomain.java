package com.smartlb.smartlb_ai.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * Validates that a string is a valid FQDN / domain name.
 *
 * <p>Supported format: Standard internet domain name with at least one dot
 * (e.g., example.com, api.subdomain.org).
 * Schemes, paths, ports, and trailing slashes are strictly disallowed.
 */
@Documented
@Constraint(validatedBy = ValidDomainValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDomain {

    String message() default "Must be a valid domain name (e.g., example.com or app.example.com) without scheme, port, or path";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
