package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.UserMfaCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserMfaCredentialRepository extends JpaRepository<UserMfaCredential, Long> {
    Optional<UserMfaCredential> findByUserId(Long userId);
    boolean existsByUserId(Long userId);
}

