package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.UserSession;
import com.smartlb.smartlb_ai.enums.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, Long> {
    Optional<UserSession> findBySessionUuid(String sessionUuid);
    List<UserSession> findByUserIdAndStatus(Long userId, SessionStatus status);
    List<UserSession> findByUserId(Long userId);
    List<UserSession> findByStatusAndExpiresAtBefore(SessionStatus status, Instant now);
    long countByStatus(SessionStatus status);
}

