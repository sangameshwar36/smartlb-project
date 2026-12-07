package com.smartlb.smartlb_ai.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.Instant;

/**
 * Returns a structured JSON 401 response when an unauthenticated request
 * reaches a protected endpoint.
 *
 * <p>Spring Security's default behaviour redirects to a login page, which is
 * inappropriate for a REST API. This entry point overrides that behaviour.
 * JSON is written manually to avoid introducing a Jackson compile dependency
 * on this isolated security class.
 */
@Component
@Slf4j
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException authException
    ) throws IOException {
        log.debug("Unauthenticated access attempt to: {}", request.getRequestURI());

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        String body = String.format(
            "{\"timestamp\":\"%s\",\"status\":401,\"error\":\"UNAUTHORIZED\"," +
            "\"message\":\"Authentication is required to access this resource.\"," +
            "\"path\":\"%s\"}",
            Instant.now(),
            escapeJson(request.getRequestURI())
        );

        try (PrintWriter writer = response.getWriter()) {
            writer.write(body);
        }
    }

    /** Minimal JSON string escaping to prevent injection via the URI. */
    private String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
