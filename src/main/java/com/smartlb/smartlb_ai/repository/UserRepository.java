package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for {@link User} entities.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Find a user by their email address.
     * Used during authentication and duplicate-email checks.
     *
     * @param email the normalised (lowercase) email address
     * @return an Optional containing the user, or empty if not found
     */
    Optional<User> findByEmail(String email);

    /**
     * Check whether an email address is already registered.
     * More efficient than loading the full entity for a duplicate check.
     *
     * @param email the normalised email address
     * @return true if a user with this email exists
     */
    boolean existsByEmail(String email);
}
