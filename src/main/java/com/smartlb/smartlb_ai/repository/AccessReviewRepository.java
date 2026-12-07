package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.AccessReview;
import com.smartlb.smartlb_ai.enums.ReviewDecision;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AccessReviewRepository extends JpaRepository<AccessReview, Long> {
    Page<AccessReview> findByDecision(ReviewDecision decision, Pageable pageable);

    List<AccessReview> findByDecisionAndReviewDueDateBefore(ReviewDecision decision, Instant cutoff);

    long countByDecision(ReviewDecision decision);
}
