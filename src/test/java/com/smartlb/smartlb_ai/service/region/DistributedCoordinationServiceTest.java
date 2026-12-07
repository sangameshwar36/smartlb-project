package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.entity.DistributedLock;
import com.smartlb.smartlb_ai.repository.DistributedLockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DistributedCoordinationService Unit Tests")
class DistributedCoordinationServiceTest {

    @Mock
    private DistributedLockRepository lockRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private DistributedCoordinationService coordinationService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        coordinationService = new DistributedCoordinationService(lockRepository, transactionManager);
    }

    @Test
    @DisplayName("tryAcquireLock acquires brand new lock successfully")
    void testAcquireNewLock() {
        when(lockRepository.findById("TEST_LOCK")).thenReturn(Optional.empty());
        when(lockRepository.insertLock(eq("TEST_LOCK"), eq("node-1"), any(), any())).thenReturn(1);

        boolean acquired = coordinationService.tryAcquireLock("TEST_LOCK", "node-1", Duration.ofSeconds(30));

        assertThat(acquired).isTrue();
        verify(lockRepository, times(1)).insertLock(eq("TEST_LOCK"), eq("node-1"), any(), any());
    }

    @Test
    @DisplayName("tryAcquireLock renews lease if held by same instance")
    void testRenewSameInstance() {
        DistributedLock existing = DistributedLock.builder()
            .lockKey("TEST_LOCK")
            .lockedBy("node-1")
            .acquiredAt(Instant.now().minusSeconds(10))
            .expiresAt(Instant.now().plusSeconds(20))
            .build();

        when(lockRepository.findById("TEST_LOCK")).thenReturn(Optional.of(existing));
        when(lockRepository.saveAndFlush(any(DistributedLock.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean acquired = coordinationService.tryAcquireLock("TEST_LOCK", "node-1", Duration.ofSeconds(30));

        assertThat(acquired).isTrue();
        verify(lockRepository, times(1)).saveAndFlush(existing);
    }

    @Test
    @DisplayName("tryAcquireLock rejects acquisition if held by another active node")
    void testRejectOtherLiveNode() {
        DistributedLock existing = DistributedLock.builder()
            .lockKey("TEST_LOCK")
            .lockedBy("node-2")
            .acquiredAt(Instant.now().minusSeconds(5))
            .expiresAt(Instant.now().plusSeconds(25)) // Still valid
            .build();

        when(lockRepository.findById("TEST_LOCK")).thenReturn(Optional.of(existing));

        boolean acquired = coordinationService.tryAcquireLock("TEST_LOCK", "node-1", Duration.ofSeconds(30));

        assertThat(acquired).isFalse();
        verify(lockRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("tryAcquireLock takes over expired lock from dead node")
    void testTakeOverExpiredLock() {
        DistributedLock expired = DistributedLock.builder()
            .lockKey("TEST_LOCK")
            .lockedBy("node-dead")
            .acquiredAt(Instant.now().minusSeconds(100))
            .expiresAt(Instant.now().minusSeconds(10)) // Expired!
            .build();

        when(lockRepository.findById("TEST_LOCK")).thenReturn(Optional.of(expired));
        when(lockRepository.saveAndFlush(any(DistributedLock.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean acquired = coordinationService.tryAcquireLock("TEST_LOCK", "node-1", Duration.ofSeconds(30));

        assertThat(acquired).isTrue();
        assertThat(expired.getLockedBy()).isEqualTo("node-1");
    }

    @Test
    @DisplayName("releaseLock returns true when lock is successfully released")
    void testReleaseLockSuccess() {
        when(lockRepository.releaseLock("TEST_LOCK", "node-1")).thenReturn(1);

        boolean released = coordinationService.releaseLock("TEST_LOCK", "node-1");

        assertThat(released).isTrue();
        verify(lockRepository, times(1)).releaseLock("TEST_LOCK", "node-1");
    }
}

