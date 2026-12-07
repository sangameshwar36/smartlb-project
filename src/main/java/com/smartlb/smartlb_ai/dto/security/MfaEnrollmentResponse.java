package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.MfaStatus;
import lombok.Builder;

import java.util.List;

@Builder
public record MfaEnrollmentResponse(
    String secretKeyBase32,
    String qrCodeUri,
    List<String> recoveryBackupCodes,
    MfaStatus status
) {}

