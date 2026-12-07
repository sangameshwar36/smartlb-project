package com.smartlb.smartlb_ai.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Host and Domain Validator Tests")
class HostAndDomainValidatorTest {

    private final ValidHostValidator hostValidator = new ValidHostValidator();
    private final ValidDomainValidator domainValidator = new ValidDomainValidator();

    @ParameterizedTest
    @ValueSource(strings = {
        "192.168.1.1",
        "10.0.0.1",
        "127.0.0.1",
        "backend.internal",
        "api-server-1.service.local",
        "my-host",
        "sub.domain.example.com"
    })
    @DisplayName("Valid hosts should pass validation")
    void testValidHosts(String host) {
        assertThat(hostValidator.isValid(host, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "   ",
        "http://backend.internal",
        "https://192.168.1.1",
        "backend.internal:8080",
        "192.168.1.1:443",
        "192.168.1.999",
        "192.168.1",
        "backend/path",
        "backend?query=1",
        "user@host.com",
        "host#fragment"
    })
    @DisplayName("Invalid or unsafe hosts must be rejected")
    void testInvalidHosts(String host) {
        assertThat(hostValidator.isValid(host, null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "example.com",
        "app.smartlb.ai",
        "my-store.co.uk",
        "api.v2.internal.net"
    })
    @DisplayName("Valid domains should pass validation")
    void testValidDomains(String domain) {
        assertThat(domainValidator.isValid(domain, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "   ",
        "localhost",
        "singleword",
        "http://example.com",
        "https://example.com",
        "example.com:8080",
        "example.com/path",
        "example..com",
        "-example.com"
    })
    @DisplayName("Invalid domains must be rejected")
    void testInvalidDomains(String domain) {
        assertThat(domainValidator.isValid(domain, null)).isFalse();
    }
}
