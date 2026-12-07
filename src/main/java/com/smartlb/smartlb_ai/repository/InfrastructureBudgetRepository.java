package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.InfrastructureBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InfrastructureBudgetRepository extends JpaRepository<InfrastructureBudget, Long> {
    List<InfrastructureBudget> findByTenantId(Long tenantId);
    Optional<InfrastructureBudget> findByIdAndTenantId(Long id, Long tenantId);
    List<InfrastructureBudget> findByAlertActiveTrue();
}

