package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.multicloud.*;
import com.smartlb.smartlb_ai.service.multicloud.HybridEdgeAgentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/edge-agents")
@RequiredArgsConstructor
@Slf4j
public class HybridEdgeAgentController {

    private final HybridEdgeAgentService edgeAgentService;

    @GetMapping
    public ResponseEntity<MultiCloudFleetSummaryDto> getFleetSummary(@PathVariable Long tenantId) {
        return ResponseEntity.ok(edgeAgentService.getFleetSummary(tenantId));
    }

    @PostMapping("/register")
    public ResponseEntity<EdgeAgentRegistrationResponse> registerAgent(
        @PathVariable Long tenantId,
        @Valid @RequestBody EdgeAgentRegistrationRequest request
    ) {
        EdgeAgentRegistrationResponse response = edgeAgentService.registerAgent(tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<EdgeAgentHeartbeatResponse> processHeartbeat(
        @PathVariable Long tenantId,
        @RequestHeader(value = "X-Agent-Token", required = false) String agentTokenHeader,
        @RequestHeader(value = "Authorization", required = false) String authHeader,
        @Valid @RequestBody EdgeAgentHeartbeatRequest request
    ) {
        String token = agentTokenHeader;
        if ((token == null || token.isBlank()) && authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7).trim();
        }
        EdgeAgentHeartbeatResponse response = edgeAgentService.processHeartbeat(tenantId, token, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{agentIdentifier}/revoke")
    public ResponseEntity<Void> revokeAgent(
        @PathVariable Long tenantId,
        @PathVariable String agentIdentifier
    ) {
        edgeAgentService.revokeAgent(tenantId, agentIdentifier);
        return ResponseEntity.noContent().build();
    }
}
