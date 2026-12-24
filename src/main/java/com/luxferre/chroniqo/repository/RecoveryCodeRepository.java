package com.luxferre.chroniqo.repository;

import com.luxferre.chroniqo.model.RecoveryCode;
import com.luxferre.chroniqo.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link RecoveryCode} entities (AUTH-2).
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, Long> {

    List<RecoveryCode> findByUserOrderByCreatedAtAsc(User user);

    Optional<RecoveryCode> findByUserAndCodeHashAndUsedAtIsNull(User user, String codeHash);

    long deleteByUser(User user);
}
