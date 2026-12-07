package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.security.AuthTokenPairResponse;
import com.smartlb.smartlb_ai.dto.security.RefreshTokenRequest;
import com.smartlb.smartlb_ai.dto.security.UserSessionResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.security.DdosProtectionService;
import com.smartlb.smartlb_ai.service.security.SessionManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/sessions")
@RequiredArgsConstructor
@Slf4j
public class SessionController {

    private final SessionManagementService sessionService;
    private final DdosProtectionService ddosService;
    private final UserRepository userRepository;

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenPairResponse> refreshSession(
        @Valid @RequestBody RefreshTokenRequest request,
        HttpServletRequest httpRequest
    ) {
        String clientIp = ddosService.extractClientIp(httpRequest);
        AuthTokenPairResponse pair = sessionService.rotateRefreshToken(request.refreshToken(), clientIp);
        return ResponseEntity.ok(pair);
    }

    @GetMapping("/me")
    public ResponseEntity<List<UserSessionResponse>> getMySessions(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));

        List<UserSessionResponse> sessions = sessionService.getUserSessions(user.getId());
        return ResponseEntity.ok(sessions);
    }

    @DeleteMapping("/{sessionUuid}")
    public ResponseEntity<?> revokeSession(
        @PathVariable String sessionUuid,
        Authentication authentication
    ) {
        sessionService.revokeSession(sessionUuid, "User initiated remote logout");
        return ResponseEntity.ok("Session terminated.");
    }

    @DeleteMapping("/all")
    public ResponseEntity<?> revokeAllSessions(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));

        sessionService.revokeAllUserSessions(user.getId(), "User terminated all devices");
        return ResponseEntity.ok("All sessions terminated across all devices.");
    }
}

