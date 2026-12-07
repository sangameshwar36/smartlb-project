package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.service.region.GlobalFailoverService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/admin/failover")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminFailoverController {

    private final GlobalFailoverService failoverService;

    @GetMapping("/history")
    public ResponseEntity<PageResponse<FailoverEventResponse>> getFailoverHistory(
        @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(PageResponse.of(failoverService.getFailoverHistory(pageable)));
    }

    @PostMapping("/{id}/reverse")
    public ResponseEntity<FailoverEventResponse> reverseFailover(
        @PathVariable Long id,
        Principal principal
    ) {
        String actor = principal != null ? principal.getName() : "Administrator";
        return ResponseEntity.ok(failoverService.reverseFailover(id, actor));
    }
}

