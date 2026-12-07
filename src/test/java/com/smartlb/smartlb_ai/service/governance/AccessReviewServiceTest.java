package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.AccessReviewDecisionRequest;
import com.smartlb.smartlb_ai.entity.AccessReview;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.ReviewDecision;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.repository.AccessReviewRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AccessReviewService Unit Tests")
class AccessReviewServiceTest {

    @Mock
    private AccessReviewRepository accessReviewRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLoggingService auditLoggingService;

    private AccessReviewService accessReviewService;

    @BeforeEach
    void setUp() {
        accessReviewService = new AccessReviewService(accessReviewRepository, userRepository, auditLoggingService);
    }

    @Test
    @DisplayName("generateAccessReviews creates pending reviews for users")
    void generateAccessReviews_Success() {
        User u1 = User.builder().id(1L).email("admin@smartlb.ai").role(Role.ADMIN).build();
        User u2 = User.builder().id(2L).email("user@smartlb.ai").role(Role.CUSTOMER).build();

        when(userRepository.findAll()).thenReturn(List.of(u1, u2));

        int count = accessReviewService.generateAccessReviews();

        assertThat(count).isEqualTo(2);
        verify(accessReviewRepository, times(2)).save(any(AccessReview.class));
    }

    @Test
    @DisplayName("Separation of duties: Reviewer cannot certify their own access privileges")
    void recordDecision_SelfReview_ThrowsAccessDenied() {
        AccessReview review = AccessReview.builder()
                .id(15L)
                .userId(1L)
                .userEmail("admin@smartlb.ai")
                .roleReviewed("ROLE_ADMIN")
                .decision(ReviewDecision.PENDING)
                .reviewDueDate(Instant.now().plusSeconds(3600))
                .build();

        when(accessReviewRepository.findById(15L)).thenReturn(Optional.of(review));

        AccessReviewDecisionRequest request = new AccessReviewDecisionRequest(ReviewDecision.APPROVED,
                "Self recertification");

        assertThatThrownBy(() -> accessReviewService.recordDecision(15L, request, "admin@smartlb.ai", 1L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Separation of duties violation");
    }

    @Test
    @DisplayName("Independent admin can record valid access review decision")
    void recordDecision_IndependentAdmin_Success() {
        AccessReview review = AccessReview.builder()
                .id(25L)
                .userId(2L)
                .userEmail("tenant-admin@company.com")
                .roleReviewed("ROLE_TENANT_ADMIN")
                .decision(ReviewDecision.PENDING)
                .reviewDueDate(Instant.now().plusSeconds(3600))
                .build();

        when(accessReviewRepository.findById(25L)).thenReturn(Optional.of(review));
        when(accessReviewRepository.save(any(AccessReview.class))).thenAnswer(i -> i.getArgument(0));

        AccessReviewDecisionRequest request = new AccessReviewDecisionRequest(ReviewDecision.APPROVED,
                "Verified quarterly compliance");

        AccessReview decided = accessReviewService.recordDecision(25L, request, "sec-officer@smartlb.ai", 99L);

        assertThat(decided.getDecision()).isEqualTo(ReviewDecision.APPROVED);
        assertThat(decided.getReviewerEmail()).isEqualTo("sec-officer@smartlb.ai");
        assertThat(decided.getDecidedAt()).isNotNull();

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.GOVERNANCE),
                eq("ACCESS_REVIEW_DECISION"),
                eq("sec-officer@smartlb.ai"),
                anyString(),
                eq(99L),
                isNull(),
                eq("AccessReview"),
                eq("25"),
                eq(AuditStatus.SUCCESS),
                anyMap(),
                isNull(),
                isNull());
    }
}
