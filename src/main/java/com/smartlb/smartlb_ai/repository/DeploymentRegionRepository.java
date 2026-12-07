package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeploymentRegionRepository extends JpaRepository<DeploymentRegion, Long> {
    Optional<DeploymentRegion> findByRegionId(String regionId);
    List<DeploymentRegion> findByEnabledTrue();
    List<DeploymentRegion> findByStatus(RegionStatus status);
    List<DeploymentRegion> findByStatusAndEnabledTrue(RegionStatus status);
    boolean existsByRegionId(String regionId);
    long countByStatus(RegionStatus status);
}

