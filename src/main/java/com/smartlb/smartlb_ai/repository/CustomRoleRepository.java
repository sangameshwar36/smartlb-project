package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.CustomRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomRoleRepository extends JpaRepository<CustomRole, Long> {

    List<CustomRole> findByTenantId(Long tenantId);

    Optional<CustomRole> findByIdAndTenantId(Long id, Long tenantId);

    Optional<CustomRole> findByTenantIdAndName(Long tenantId, String name);

    boolean existsByTenantIdAndName(Long tenantId, String name);
}
