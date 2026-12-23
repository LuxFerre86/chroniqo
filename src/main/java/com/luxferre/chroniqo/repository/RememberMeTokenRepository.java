package com.luxferre.chroniqo.repository;

import com.luxferre.chroniqo.model.RememberMeToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link RememberMeToken} entities.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public interface RememberMeTokenRepository extends JpaRepository<RememberMeToken, String> {

    Optional<RememberMeToken> findBySeries(String series);

    List<RememberMeToken> findByUsernameOrderByLastUsedDesc(String username);

    void deleteByUsername(String username);

    void deleteByUsernameAndSeriesNot(String username, String series);

    long deleteByLastUsedBefore(LocalDateTime cutoff);
}
