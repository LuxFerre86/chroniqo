package com.luxferre.chroniqo.repository;

import com.luxferre.chroniqo.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link User} entities.
 *
 * @author Luxferre86
 * @since 14.02.2026
 */
public interface UserRepository extends JpaRepository<User, String> {

    Optional<User> findByEmail(String email);

    Optional<User> findByVerificationTokenHash(String tokenHash);

    Optional<User> findByResetTokenHash(String tokenHash);

    boolean existsByTotpEnabledTrue();
}
