package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ApprovalRequest;
import com.smartlb.smartlb_ai.enums.ApprovalStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, Long> {
    Page<ApprovalRequest> findByStatus(ApprovalStatus status, Pageable pageable);

    List<ApprovalRequest> findByStatusAndExpiresAtBefore(ApprovalStatus status, Instant cutoff);

    long countByStatus(ApprovalStatus status);
}
