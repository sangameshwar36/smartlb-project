package com.smartlb.smartlb_ai.service.observability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("StructuredLogService Unit Tests")
class StructuredLogServiceTest {

    private final StructuredLogService logService = new StructuredLogService();

    @Test
    @DisplayName("Logs structured entry and automatically redacts credentials")
    void log_AutoRedactsSensitiveData() {
        StructuredLogEntry entry = logService.log(
            "INFO",
            "smartlb-proxy",
            1L,
            10L,
            "trace-999",
            "span-111",
            "proxy.request",
            "REQUEST_ROUTED",
            "Processed request with api_key: slb_live_01c1646abcdef01234567890abcdef",
            null,
            Map.of("secret", "whsec_abcdef1234567890abcdef1234567890")
        );

        assertThat(entry.message()).contains("slb_live_01c1********");
        assertThat(entry.metadata().get("secret")).isEqualTo("whsec_********");
    }

    @Test
    @DisplayName("Queries logs filtered by tenant, level, and keyword")
    void queryLogs_FiltersCorrectly() {
        logService.log("INFO", "proxy", 1L, 10L, "t1", "s1", "op", "ev", "Health check OK", null, null);
        logService.log("ERROR", "proxy", 1L, 10L, "t2", "s2", "op", "ev", "Connection refused to backend", "CONN_ERROR", null);
        logService.log("INFO", "proxy", 2L, 20L, "t3", "s3", "op", "ev", "Different tenant log", null, null);

        List<StructuredLogEntry> results = logService.queryLogs(1L, null, "ERROR", null, null, 10);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).message()).contains("Connection refused");
        assertThat(results.get(0).tenantId()).isEqualTo(1L);
    }
}

