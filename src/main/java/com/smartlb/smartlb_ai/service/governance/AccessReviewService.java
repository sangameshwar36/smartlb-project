package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.AccessReviewDecisionRequest;
import com.smartlb.smartlb_ai.dto.governance.AccessReviewResponse;
import com.smartlb.smartlb_ai.entity.AccessReview;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.ReviewDecision;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.AccessReviewRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class AccessReviewService {

    private final AccessReviewRepository accessReviewRepository;
    private final UserRepository userRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public AccessReviewService(
        AccessReviewRepository accessReviewRepository,
        UserRepository userRepository,
        AuditLoggingService auditLoggingService
    ) {
        this.accessReviewRepository = accessReviewRepository;
        this.userRepository = userRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @Transactional
    public int generateAccessReviews() {
        List<User> users = userRepository.findAll();
        Instant dueDate = Instant.now().plus(Duration.ofDays(90));
        int generatedCount = 0;

        for (User u : users) {
            AccessReview review = AccessReview.builder()
                .userId(u.getId())
                .userEmail(u.getEmail())
                .roleReviewed(u.getRole() != null ? u.getRole().name() : "ROLE_TENANT_USER")
                .tenantId(null)
                .decision(ReviewDecision.PENDING)
                .reviewDueDate(dueDate)
                .build();
            accessReviewRepository.save(review);
            generatedCount++;
        }

        log.info("[ACCESS REVIEW] Generated {} privilege reviews with due date {}", generatedCount, dueDate);
        return generatedCount;
    }

    @Transactional
    public AccessReview recordDecision(
        Long reviewId,
        AccessReviewDecisionRequest request,
        String reviewerEmail,
        Long reviewerId
    ) {
        AccessReview review = accessReviewRepository.findById(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException("Access review not found with id: " + reviewId));

        // Enforce Separation of Duties: reviewer cannot be the subject of the review
        if (reviewerEmail != null && reviewerEmail.equalsIgnoreCase(review.getUserEmail())) {
            throw new AccessDeniedException("Separation of duties violation: An administrator cannot certify their own access privileges.");
        }

        review.setDecision(request.decision());
        review.setJustification(request.justification());
        review.setReviewerEmail(reviewerEmail);
        review.setReviewerId(reviewerId);
        review.setDecidedAt(Instant.now());

        AccessReview saved = accessReviewRepository.save(review);
        log.info("[ACCESS REVIEW DECIDED] id={} user={} decision={} reviewer={}",
            saved.getId(), saved.getUserEmail(), saved.getDecision(), saved.getReviewerEmail());

        auditLoggingService.logEvent(
            AuditCategory.GOVERNANCE,
            "ACCESS_REVIEW_DECISION",
            reviewerEmail,
            "ROLE_ADMIN",
            reviewerId,
            saved.getTenantId(),
            "AccessReview",
            String.valueOf(saved.getId()),
            AuditStatus.SUCCESS,
            Map.of("decision", saved.getDecision().name(), "targetUser", saved.getUserEmail(), "role", saved.getRoleReviewed()),
            null,
            null
        );

        return saved;
    }

    public Page<AccessReviewResponse> getPendingReviews(Pageable pageable) {
        return accessReviewRepository.findByDecision(ReviewDecision.PENDING, pageable).map(this::toResponse);
    }

    public Page<AccessReviewResponse> getAllReviews(Pageable pageable) {
        return accessReviewRepository.findAll(pageable).map(this::toResponse);
    }

    public long getPendingCount() {
        return accessReviewRepository.countByDecision(ReviewDecision.PENDING);
    }

    public AccessReviewResponse toResponse(AccessReview r) {
        return new AccessReviewResponse(
            r.getId(),
            r.getUserId(),
            r.getUserEmail(),
            r.getRoleReviewed(),
            r.getTenantId(),
            r.getReviewerId(),
            r.getReviewerEmail(),
            r.getDecision(),
            r.getJustification(),
            r.getReviewDueDate(),
            r.getDecidedAt(),
            r.getCreatedAt()
        );
    }
}
