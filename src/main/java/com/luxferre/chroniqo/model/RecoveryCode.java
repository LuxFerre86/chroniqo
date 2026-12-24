package com.luxferre.chroniqo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * JPA entity representing a single-use recovery code of a user's two-factor
 * authentication (AUTH-2).
 *
 * <p>Following the SEC-1 standard, only the SHA-256 hash of the code is
 * stored; the plaintext is shown to the user exactly once when the codes are
 * generated. A code becomes unusable as soon as {@code usedAt} is set, which
 * happens on the first successful use (login or a critical action).
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Getter
@Setter
@Entity
@Table(name = "recovery_codes",
        indexes = @Index(name = "idx_recovery_codes_user", columnList = "user_id"))
@NoArgsConstructor
public class RecoveryCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** SHA-256 hash (lowercase hex) of the plaintext recovery code, SEC-1 standard. */
    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** When the code was consumed; {@code null} while the code is still unused. */
    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    /**
     * Returns whether the code has already been consumed; unused codes are
     * the only ones accepted for verification.
     *
     * @return {@code true} once {@code usedAt} is set
     */
    public boolean isUsed() {
        return usedAt != null;
    }
}
