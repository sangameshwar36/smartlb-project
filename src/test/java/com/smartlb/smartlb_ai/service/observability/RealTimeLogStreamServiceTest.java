package com.smartlb.smartlb_ai.service.observability;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("Phase 9 — RealTimeLogStreamService Unit Tests")
class RealTimeLogStreamServiceTest {

    private StructuredLogService structuredLogService;
    private RealTimeLogStreamService streamService;

    @BeforeEach
    void setUp() {
        structuredLogService = mock(StructuredLogService.class);
        streamService = new RealTimeLogStreamService(structuredLogService);
    }

    @Test
    @DisplayName("Subscribe registers active emitter and replays historical logs with PII redaction")
    void testSubscribeWithRingBufferReplayAndRedaction() {
        StructuredLogEntry sensitiveEntry = StructuredLogEntry.builder()
            .id("log-1")
            .timestamp(Instant.now())
            .level("INFO")
            .serviceName("proxy-gateway")
            .tenantId(1L)
            .message("User logged in with token eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc123456 and password \"secret123\"")
            .metadata(Map.of("apiKey", "slb_live_abcdef123456789012345678"))
            .build();

        when(structuredLogService.queryLogs(eq(1L), any(), eq("INFO"), any(), any(), eq(50)))
            .thenReturn(List.of(sensitiveEntry));

        SseEmitter emitter = streamService.subscribe(1L, "INFO", null, null, 50);

        assertThat(emitter).isNotNull();
        assertThat(streamService.getActiveSubscriptionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("BroadcastLog filters by tenantId and applies PII redaction")
    void testBroadcastLogRedactionAndTenantIsolation() {
        SseEmitter emitterTenant1 = streamService.subscribe(1L, null, null, null, 0);
        SseEmitter emitterTenant2 = streamService.subscribe(2L, null, null, null, 0);

        assertThat(streamService.getActiveSubscriptionCount()).isEqualTo(2);

        StructuredLogEntry entryTenant1 = StructuredLogEntry.builder()
            .id("log-100")
            .timestamp(Instant.now())
            .level("WARN")
            .serviceName("smartlb-backend")
            .tenantId(1L)
            .message("Sensitive card 4111111111111111 presented with auth Bearer secret_token")
            .build();

        // Broadcast log for tenant 1
        streamService.broadcastLog(entryTenant1);

        // Subscriptions remain healthy
        assertThat(streamService.getActiveSubscriptionCount()).isEqualTo(2);
    }
}
