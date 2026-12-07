package com.smartlb.smartlb_ai.service.observability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TraceRepositoryService Unit Tests")
class TraceRepositoryServiceTest {

    private final TraceRepositoryService repository = new TraceRepositoryService();

    @Test
    @DisplayName("Records and retrieves trace by traceId")
    void recordAndFindTrace() {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace1234567890abcdef1234567890ab")
            .tenantId(1L)
            .websiteId(10L)
            .domain("app.example.com")
            .rootOperation("GET /api/data")
            .timestamp(Instant.now())
            .totalDurationMs(45)
            .statusCode(200)
            .success(true)
            .spans(Collections.emptyList())
            .build();

        repository.recordTrace(record);

        var found = repository.findByTraceId("trace1234567890abcdef1234567890ab");
        assertThat(found).isPresent();
        assertThat(found.get().domain()).isEqualTo("app.example.com");
        assertThat(found.get().totalDurationMs()).isEqualTo(45);
    }

    @Test
    @DisplayName("Queries traces filtered by tenant and error flags")
    void queryTraces_FiltersCorrectly() {
        TraceRecord okTrace = TraceRecord.builder()
            .traceId("trace-ok-1")
            .tenantId(1L)
            .websiteId(10L)
            .success(true)
            .build();

        TraceRecord errTrace = TraceRecord.builder()
            .traceId("trace-err-1")
            .tenantId(1L)
            .websiteId(10L)
            .success(false)
            .build();

        repository.recordTrace(okTrace);
        repository.recordTrace(errTrace);

        List<TraceRecord> errors = repository.queryTraces(1L, 10L, true, 10);
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).traceId()).isEqualTo("trace-err-1");
    }
}

