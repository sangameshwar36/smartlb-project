package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DisasterRecoveryDrill;
import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DisasterRecoveryDrillRepository extends JpaRepository<DisasterRecoveryDrill, Long> {
    Optional<DisasterRecoveryDrill> findByDrillUuid(String drillUuid);
    List<DisasterRecoveryDrill> findTop20ByOrderByStartedAtDesc();
    List<DisasterRecoveryDrill> findByScenarioTypeOrderByStartedAtDesc(DisasterScenarioType scenarioType);
    long countByStatus(DrillStatus status);
}

