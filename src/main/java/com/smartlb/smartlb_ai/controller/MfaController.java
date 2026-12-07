package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.security.MfaEnrollmentResponse;
import com.smartlb.smartlb_ai.dto.security.MfaVerificationRequest;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.UserMfaCredential;
import com.smartlb.smartlb_ai.enums.MfaStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.UserMfaCredentialRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.security.TotpService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/mfa")
@RequiredArgsConstructor
@Slf4j
public class MfaController {

    private final TotpService totpService;
    private final UserMfaCredentialRepository mfaCredentialRepository;
    private final UserRepository userRepository;

    @PostMapping("/enroll")
    public ResponseEntity<MfaEnrollmentResponse> enrollMfa(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));

        String secret = totpService.generateSecret();
        List<String> backupCodes = totpService.generateBackupCodes(8);
        String qrCodeUri = totpService.getOtpAuthUri(secret, user.getEmail(), "SmartLB-AI");

        UserMfaCredential cred = mfaCredentialRepository.findByUserId(user.getId())
            .orElseGet(() -> UserMfaCredential.builder()
                .userId(user.getId())
                .build());

        cred.setSecretKeyBase32(secret);
        cred.setStatus(MfaStatus.PENDING_VERIFICATION);
        cred.setBackupCodesHashed(String.join(",", backupCodes));
        cred.setEnrolledAt(Instant.now());

        mfaCredentialRepository.save(cred);

        return ResponseEntity.ok(MfaEnrollmentResponse.builder()
            .secretKeyBase32(secret)
            .qrCodeUri(qrCodeUri)
            .recoveryBackupCodes(backupCodes)
            .status(MfaStatus.PENDING_VERIFICATION)
            .build());
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyMfa(
        Authentication authentication,
        @Valid @RequestBody MfaVerificationRequest request
    ) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));

        UserMfaCredential cred = mfaCredentialRepository.findByUserId(user.getId())
            .orElseThrow(() -> new IllegalArgumentException("MFA enrollment not initiated for this account"));

        boolean valid = totpService.verifyCode(cred.getSecretKeyBase32(), request.code(), 1);
        if (!valid) {
            return ResponseEntity.badRequest().body("Invalid 6-digit TOTP code. Please check your authenticator clock.");
        }

        cred.setStatus(MfaStatus.ENABLED);
        cred.setLastVerifiedAt(Instant.now());
        mfaCredentialRepository.save(cred);

        log.info("MFA enabled and verified successfully for user {}", email);
        return ResponseEntity.ok("Multi-Factor Authentication successfully enabled.");
    }

    @PostMapping("/disable")
    public ResponseEntity<?> disableMfa(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));

        mfaCredentialRepository.findByUserId(user.getId()).ifPresent(cred -> {
            cred.setStatus(MfaStatus.DISABLED);
            mfaCredentialRepository.save(cred);
        });

        log.info("MFA disabled for user {}", email);
        return ResponseEntity.ok("Multi-Factor Authentication disabled.");
    }
}

