package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.MfaStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "user_mfa_credentials",
    indexes = {
        @Index(name = "idx_mfa_user_id", columnList = "user_id")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserMfaCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "secret_key_base32", nullable = false, length = 128)
    private String secretKeyBase32;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private MfaStatus status;

    /**
     * Comma-separated BCrypt hashes of recovery backup codes.
     */
    @Column(name = "backup_codes_hashed", length = 1000)
    private String backupCodesHashed;

    @Column(name = "enrolled_at")
    private Instant enrolledAt;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @PrePersist
    public void prePersist() {
        if (status == null) {
            status = MfaStatus.PENDING_VERIFICATION;
        }
    }
}

