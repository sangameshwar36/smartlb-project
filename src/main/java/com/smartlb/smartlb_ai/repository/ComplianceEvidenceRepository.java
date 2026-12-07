package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ComplianceEvidence;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ComplianceEvidenceRepository extends JpaRepository<ComplianceEvidence, Long> {
    List<ComplianceEvidence> findByControlCode(String controlCode);

    Page<ComplianceEvidence> findByStatus(String status, Pageable pageable);
}
