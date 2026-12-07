package com.smartlb.smartlb_ai.service.observability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TraceContext Unit Tests")
class TraceContextTest {

    @Test
    @DisplayName("Generates valid 128-bit traceId and 64-bit spanId for root context")
    void createRoot_GeneratesValidIds() {
        TraceContext ctx = TraceContext.createRoot();
        assertThat(ctx.traceId()).hasSize(32);
        assertThat(ctx.spanId()).hasSize(16);
        assertThat(ctx.parentSpanId()).isNull();
        assertThat(ctx.sampled()).isTrue();

        String header = ctx.toTraceparent();
        assertThat(header).startsWith("00-" + ctx.traceId() + "-" + ctx.spanId() + "-01");
    }

    @Test
    @DisplayName("Parses standard W3C traceparent header correctly")
    void fromTraceparent_ValidHeader_Parses() {
        String input = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";
        TraceContext ctx = TraceContext.fromTraceparentOrNew(input);

        assertThat(ctx.traceId()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(ctx.parentSpanId()).isEqualTo("00f067aa0ba902b7");
        assertThat(ctx.spanId()).hasSize(16);
        assertThat(ctx.sampled()).isTrue();
    }

    @Test
    @DisplayName("Gracefully falls back to new root trace on null or malformed header")
    void fromTraceparent_MalformedHeader_CreatesNewRoot() {
        TraceContext ctxNull = TraceContext.fromTraceparentOrNew(null);
        assertThat(ctxNull.traceId()).hasSize(32);

        TraceContext ctxMalformed = TraceContext.fromTraceparentOrNew("invalid-traceparent");
        assertThat(ctxMalformed.traceId()).hasSize(32);
    }

    @Test
    @DisplayName("Creates child span preserving traceId and setting parentSpanId")
    void createChildSpan_PreservesTraceId() {
        TraceContext root = TraceContext.createRoot();
        TraceContext child = root.createChildSpan();

        assertThat(child.traceId()).isEqualTo(root.traceId());
        assertThat(child.parentSpanId()).isEqualTo(root.spanId());
        assertThat(child.spanId()).isNotEqualTo(root.spanId());
    }
}

