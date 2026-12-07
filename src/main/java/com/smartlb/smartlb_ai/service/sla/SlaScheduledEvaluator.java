package com.smartlb.smartlb_ai.service.sla;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.repository.SlaConfigurationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Scheduled background task that periodically evaluates all active SLAs,
 * calculates availability and error budget consumption, and records violations/alerts if breached.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SlaScheduledEvaluator {

    private final SmartLbProperties properties;
    private final SlaConfigurationRepository slaConfigurationRepository;
    private final SlaEvaluationService slaEvaluationService;

    @Scheduled(fixedDelayString = "${smartlb.sla.evaluation-interval-ms:300000}")
    public void evaluateAllActiveSlas() {
        if (properties.getSla() == null || !properties.getSla().isEnabled()) {
            return;
        }

        try {
            List<SlaConfiguration> activeSlas = slaConfigurationRepository.findAllByEnabledTrue();
            if (activeSlas.isEmpty()) {
                return;
            }

            log.debug("Starting scheduled evaluation of {} active SLA configuration(s)", activeSlas.size());
            for (SlaConfiguration sla : activeSlas) {
                try {
                    slaEvaluationService.evaluateSla(sla, null, null);
                } catch (Exception e) {
                    log.error("Failed to evaluate SLA id={} name='{}': {}", sla.getId(), sla.getName(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("Unexpected error in SLA evaluation scheduler: {}", e.getMessage(), e);
        }
    }
}

