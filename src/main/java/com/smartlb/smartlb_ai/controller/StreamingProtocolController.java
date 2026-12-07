package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolConfigDto;
import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolStatsDto;
import com.smartlb.smartlb_ai.service.protocol.StreamingProtocolService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * REST API for inspecting streaming protocol telemetry and configuring WebSocket, SSE, and gRPC settings.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/protocols")
@RequiredArgsConstructor
@Slf4j
public class StreamingProtocolController {

    private final StreamingProtocolService streamingProtocolService;

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<StreamingProtocolStatsDto> getProtocolStats(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        StreamingProtocolStatsDto stats = streamingProtocolService.getProtocolStats(tenantId, websiteId);
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/config")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<StreamingProtocolConfigDto> getProtocolConfig(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        StreamingProtocolConfigDto config = streamingProtocolService.getProtocolConfig(tenantId, websiteId);
        return ResponseEntity.ok(config);
    }

    @PutMapping("/config")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<StreamingProtocolConfigDto> updateProtocolConfig(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @RequestBody StreamingProtocolConfigDto config,
        Authentication authentication
    ) {
        String actor = authentication != null ? authentication.getName() : "system";
        StreamingProtocolConfigDto updated = streamingProtocolService.updateProtocolConfig(tenantId, websiteId, config, actor);
        return ResponseEntity.ok(updated);
    }
}
