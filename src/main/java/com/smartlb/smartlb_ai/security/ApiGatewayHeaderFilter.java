package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.service.observability.TraceContext;
import com.smartlb.smartlb_ai.service.security.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Production API Gateway correlation, tracing, and rate-limit header filter.
 * Ensures consistent end-to-end request tracing via X-Request-Id and
 * X-Correlation-Id,
 * injects client IP identification, and populates logging MDC.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class ApiGatewayHeaderFilter extends OncePerRequestFilter {

    public static final String HEADER_REQUEST_ID = "X-Request-Id";
    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String HEADER_CLIENT_IP = "X-SmartLB-Client-IP";
    public static final String HEADER_RATE_LIMIT_LIMIT = "X-RateLimit-Limit";
    public static final String HEADER_RATE_LIMIT_REMAINING = "X-RateLimit-Remaining";
    public static final String HEADER_RATE_LIMIT_RESET = "X-RateLimit-Reset";

    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_CORRELATION_ID = "correlationId";
    public static final String MDC_CLIENT_IP = "clientIp";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";

    private static final Pattern SAFE_HEADER_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

    private final ClientIpResolver clientIpResolver;

    public ApiGatewayHeaderFilter(@Autowired(required = false) ClientIpResolver clientIpResolver) {
        this.clientIpResolver = clientIpResolver != null ? clientIpResolver : new ClientIpResolver();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // 1. Extract or generate Correlation ID and Request ID
        String rawCorrelationId = request.getHeader(HEADER_CORRELATION_ID);
        String correlationId = sanitizeHeader(rawCorrelationId);
        if (correlationId == null) {
            correlationId = UUID.randomUUID().toString();
        }

        String rawRequestId = request.getHeader(HEADER_REQUEST_ID);
        String requestId = sanitizeHeader(rawRequestId);
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }

        // 2. Resolve verified client IP
        String clientIp = clientIpResolver.resolveClientIp(request);

        // 3. Resolve W3C Trace Context
        String rawTraceparent = request.getHeader(TraceContext.TRACEPARENT_HEADER);
        TraceContext traceContext = TraceContext.fromTraceparentOrNew(rawTraceparent);

        // 4. Set standard response headers
        response.setHeader(HEADER_REQUEST_ID, requestId);
        response.setHeader(HEADER_CORRELATION_ID, correlationId);
        response.setHeader(HEADER_CLIENT_IP, clientIp);
        response.setHeader(TraceContext.TRACEPARENT_HEADER, traceContext.toTraceparent());
        response.setHeader(TraceContext.X_TRACE_ID_HEADER, traceContext.traceId());

        // 5. Populate MDC for structured application logging
        MDC.put(MDC_REQUEST_ID, requestId);
        MDC.put(MDC_CORRELATION_ID, correlationId);
        MDC.put(MDC_CLIENT_IP, clientIp);
        MDC.put(MDC_TRACE_ID, traceContext.traceId());
        MDC.put(MDC_SPAN_ID, traceContext.spanId());

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Append rate-limit headers if set by rate-limiting services during request
            // processing
            Object limit = request.getAttribute(HEADER_RATE_LIMIT_LIMIT);
            Object remaining = request.getAttribute(HEADER_RATE_LIMIT_REMAINING);
            Object reset = request.getAttribute(HEADER_RATE_LIMIT_RESET);

            if (limit != null && !response.containsHeader(HEADER_RATE_LIMIT_LIMIT)) {
                response.setHeader(HEADER_RATE_LIMIT_LIMIT, String.valueOf(limit));
            }
            if (remaining != null && !response.containsHeader(HEADER_RATE_LIMIT_REMAINING)) {
                response.setHeader(HEADER_RATE_LIMIT_REMAINING, String.valueOf(remaining));
            }
            if (reset != null && !response.containsHeader(HEADER_RATE_LIMIT_RESET)) {
                response.setHeader(HEADER_RATE_LIMIT_RESET, String.valueOf(reset));
            }

            MDC.remove(MDC_REQUEST_ID);
            MDC.remove(MDC_CORRELATION_ID);
            MDC.remove(MDC_CLIENT_IP);
            MDC.remove(MDC_TRACE_ID);
            MDC.remove(MDC_SPAN_ID);
        }
    }

    private String sanitizeHeader(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || !SAFE_HEADER_PATTERN.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
    }
}
