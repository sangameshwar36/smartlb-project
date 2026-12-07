package com.smartlb.smartlb_ai.service.sla;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.repository.SlaConfigurationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlaScheduledEvaluator Unit Tests")
class SlaScheduledEvaluatorTest {

    @Mock
    private SmartLbProperties properties;

    @Mock
    private SlaConfigurationRepository slaConfigurationRepository;

    @Mock
    private SlaEvaluationService slaEvaluationService;

    @InjectMocks
    private SlaScheduledEvaluator scheduledEvaluator;

    private SmartLbProperties.SlaProperties slaProperties;

    @BeforeEach
    void setUp() {
        slaProperties = new SmartLbProperties.SlaProperties();
        slaProperties.setEnabled(true);
    }

    @Test
    @DisplayName("evaluateAllActiveSlas does nothing when disabled")
    void testDisabledDoesNothing() {
        slaProperties.setEnabled(false);
        when(properties.getSla()).thenReturn(slaProperties);

        scheduledEvaluator.evaluateAllActiveSlas();

        verifyNoInteractions(slaConfigurationRepository);
        verifyNoInteractions(slaEvaluationService);
    }

    @Test
    @DisplayName("evaluateAllActiveSlas evaluates all active configurations")
    void testEvaluatesActiveSlas() {
        when(properties.getSla()).thenReturn(slaProperties);

        SlaConfiguration sla1 = SlaConfiguration.builder().id(1L).name("SLA 1").enabled(true).build();
        SlaConfiguration sla2 = SlaConfiguration.builder().id(2L).name("SLA 2").enabled(true).build();

        when(slaConfigurationRepository.findAllByEnabledTrue()).thenReturn(List.of(sla1, sla2));

        scheduledEvaluator.evaluateAllActiveSlas();

        verify(slaEvaluationService, times(1)).evaluateSla(sla1, null, null);
        verify(slaEvaluationService, times(1)).evaluateSla(sla2, null, null);
    }

    @Test
    @DisplayName("evaluateAllActiveSlas continues even if one evaluation fails")
    void testContinuesOnException() {
        when(properties.getSla()).thenReturn(slaProperties);

        SlaConfiguration sla1 = SlaConfiguration.builder().id(1L).name("SLA 1").enabled(true).build();
        SlaConfiguration sla2 = SlaConfiguration.builder().id(2L).name("SLA 2").enabled(true).build();

        when(slaConfigurationRepository.findAllByEnabledTrue()).thenReturn(List.of(sla1, sla2));
        doThrow(new RuntimeException("Simulated error")).when(slaEvaluationService).evaluateSla(sla1, null, null);

        scheduledEvaluator.evaluateAllActiveSlas();

        verify(slaEvaluationService, times(1)).evaluateSla(sla1, null, null);
        verify(slaEvaluationService, times(1)).evaluateSla(sla2, null, null);
    }
}

