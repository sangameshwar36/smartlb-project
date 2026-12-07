package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DisasterScenario;
import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DisasterScenarioRepository extends JpaRepository<DisasterScenario, Long> {
    Optional<DisasterScenario> findByScenarioCode(String scenarioCode);
    Optional<DisasterScenario> findByScenarioTypeAndActiveTrue(DisasterScenarioType scenarioType);
    List<DisasterScenario> findByActiveTrue();
}

