package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.RetentionPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RetentionPolicyRepository extends JpaRepository<RetentionPolicy, Long> {
    Optional<RetentionPolicy> findByDataCategory(String dataCategory);

    boolean existsByDataCategory(String dataCategory);
}
