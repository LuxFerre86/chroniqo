package com.luxferre.chroniqo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A persistent remember-me login token ("series") of one device of a user,
 * as used by {@code PersistentDeviceRememberMeServices}.
 *
 * <p>The presented token value is stored exclusively as a SHA-256 hash
 * ({@code tokenHash}), so a leaked database dump cannot be used to forge
 * remember-me cookies. The {@code series} identifier is not secret; it is
 * part of the cookie and is reused on every token rotation.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Getter
@Setter
@Entity
@Table(name = "remember_me_tokens",
        indexes = @Index(name = "idx_remember_me_tokens_username", columnList = "username"))
@NoArgsConstructor
public class RememberMeToken {

    /**
     * Stable identifier of the device's login series; part of the cookie and
     * unchanged by token rotation.
     */
    @Id
    @Column(nullable = false, length = 64)
    private String series;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * The username (email address) the token belongs to, denormalized for
     * lookups without joining the user relation.
     */
    @Column(nullable = false)
    private String username;

    /** SHA-256 hash (lowercase hex) of the currently valid token value. */
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    /** Human-readable device description derived from the login User-Agent. */
    @Column(name = "device_label", length = 120)
    private String deviceLabel;

    /** When the token was created or last rotated by a cookie auto-login. */
    @Column(name = "last_used", nullable = false)
    private LocalDateTime lastUsed = LocalDateTime.now();
}
