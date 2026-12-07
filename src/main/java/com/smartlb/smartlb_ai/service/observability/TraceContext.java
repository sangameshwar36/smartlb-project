package com.smartlb.smartlb_ai.service.observability;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * W3C TraceContext propagator and trace context container.
 * Format: 00-{trace_id}-{span_id}-{trace_flags}
 * Example: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
 */
public record TraceContext(
    String traceId,
    String spanId,
    String parentSpanId,
    boolean sampled
) {
    public static final String TRACEPARENT_HEADER = "traceparent";
    public static final String TRACESTATE_HEADER = "tracestate";
    public static final String X_TRACE_ID_HEADER = "X-Trace-Id";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    public static String generateTraceId() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HEX.formatHex(bytes);
    }

    public static String generateSpanId() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return HEX.formatHex(bytes);
    }

    /**
     * Creates a new root trace context with randomly generated 128-bit traceId and 64-bit spanId.
     */
    public static TraceContext createRoot() {
        return new TraceContext(generateTraceId(), generateSpanId(), null, true);
    }

    /**
     * Parses an incoming W3C traceparent header. If missing or malformed, creates a fresh root context.
     */
    public static TraceContext fromTraceparentOrNew(String traceparent) {
        if (traceparent != null && !traceparent.isBlank()) {
            String[] parts = traceparent.trim().split("-");
            if (parts.length >= 4 && "00".equals(parts[0]) && parts[1].length() == 32 && parts[2].length() == 16) {
                String traceId = parts[1].toLowerCase();
                String parentSpanId = parts[2].toLowerCase();
                boolean sampled = "01".equals(parts[3]);
                String childSpanId = generateSpanId();
                return new TraceContext(traceId, childSpanId, parentSpanId, sampled);
            }
        }
        return createRoot();
    }

    /**
     * Serializes this context into standard W3C traceparent format.
     */
    public String toTraceparent() {
        return String.format("00-%s-%s-%s", traceId, spanId, sampled ? "01" : "00");
    }

    /**
     * Creates a child span context under the same trace.
     */
    public TraceContext createChildSpan() {
        return new TraceContext(this.traceId, generateSpanId(), this.spanId, this.sampled);
    }
}

