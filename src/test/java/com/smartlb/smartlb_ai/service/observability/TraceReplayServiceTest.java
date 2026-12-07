package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayRequest;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayResult;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceWaterfallDto;
import com.smartlb.smartlb_ai.entity.EdgeRule;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.repository.EdgeRuleRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 9 — TraceReplayService Unit Tests")
class TraceReplayServiceTest {

    @Mock private TraceRepositoryService traceRepositoryService;
    @Mock private EdgeRuleRepository edgeRuleRepository;
    @Mock private WebsiteRepository websiteRepository;

    private TraceReplayService traceReplayService;

    @BeforeEach
    void setUp() {
        traceReplayService = new TraceReplayService(traceRepositoryService, edgeRuleRepository, websiteRepository);
    }

    @Test
    @DisplayName("Build waterfall: reconstructs 6 proxy pipeline hops and flags bottleneck")
    void testBuildWaterfallReconstruction() {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace-wf-1")
            .tenantId(1L)
            .websiteId(10L)
            .domain("shop.example.com")
            .rootOperation("/api/v1/catalog")
            .timestamp(Instant.now())
            .totalDurationMs(180)
            .statusCode(200)
            .success(true)
            .spans(List.of())
            .build();

        when(traceRepositoryService.findByTraceId("trace-wf-1")).thenReturn(Optional.of(record));

        TraceWaterfallDto waterfall = traceReplayService.buildWaterfall("trace-wf-1", 1L);

        assertThat(waterfall).isNotNull();
        assertThat(waterfall.getHops()).hasSize(6);
        assertThat(waterfall.getBottleneckHop()).contains("Upstream Backend");
    }

    @Test
    @DisplayName("Build waterfall: enforces strict tenant isolation and throws AccessDeniedException on IDOR")
    void testBuildWaterfallIdorRejection() {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace-tenant-2")
            .tenantId(2L)
            .build();

        when(traceRepositoryService.findByTraceId("trace-tenant-2")).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> traceReplayService.buildWaterfall("trace-tenant-2", 1L))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("belongs to another tenant");
    }

    @Test
    @DisplayName("Replay trace: simulates edge rule blocking with 403 status and POLICY_BLOCKED verdict")
    void testReplayTracePolicyBlocked() {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace-replay-block")
            .tenantId(1L)
            .websiteId(10L)
            .rootOperation("/admin/config")
            .totalDurationMs(220)
            .statusCode(200)
            .success(true)
            .build();

        Website website = Website.builder().id(10L).domain("shop.example.com").build();
        EdgeRule blockAdminRule = EdgeRule.builder()
            .name("Block admin endpoints from edge")
            .pathPattern("/admin/*")
            .action(EdgeRuleAction.BLOCK)
            .enabled(true)
            .priority(1)
            .build();

        when(traceRepositoryService.findByTraceId("trace-replay-block")).thenReturn(Optional.of(record));
        when(edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(10L)).thenReturn(List.of(blockAdminRule));

        TraceReplayRequest req = TraceReplayRequest.builder()
            .overridePath("/admin/config")
            .simulateEdgeRules(true)
            .build();

        TraceReplayResult result = traceReplayService.replayTrace("trace-replay-block", 1L, req);

        assertThat(result.getReplayedAction()).isEqualTo("BLOCKED");
        assertThat(result.getReplayedStatusCode()).isEqualTo(403);
        assertThat(result.getVerdict()).isEqualTo("POLICY_BLOCKED");
        assertThat(result.getMatchedEdgeRule()).isEqualTo("Block admin endpoints from edge");
    }
}
