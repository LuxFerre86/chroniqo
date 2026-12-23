package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.RememberMeTokenRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.util.AuthTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RememberMeTokenServiceTest {

    private static final String EMAIL = "user@example.com";

    @InjectMocks
    private RememberMeTokenService service;

    @Mock
    private RememberMeTokenRepository repository;

    @Mock
    private UserRepository userRepository;

    @Test
    void create_storesOnlyTheHashOfTheTokenValue() {
        User user = new User();
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(repository.save(any(RememberMeToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(EMAIL, "series-1", "plain-token-value", "Chrome · Windows");

        ArgumentCaptor<RememberMeToken> captor = ArgumentCaptor.forClass(RememberMeToken.class);
        verify(repository).save(captor.capture());
        RememberMeToken saved = captor.getValue();
        assertThat(saved.getSeries()).isEqualTo("series-1");
        assertThat(saved.getUsername()).isEqualTo(EMAIL);
        assertThat(saved.getUser()).isEqualTo(user);
        assertThat(saved.getDeviceLabel()).isEqualTo("Chrome · Windows");
        assertThat(saved.getLastUsed()).isNotNull();
        // The plaintext value must never reach the database.
        assertThat(saved.getTokenHash()).isEqualTo(AuthTokens.sha256Hex("plain-token-value"));
        assertThat(saved.getTokenHash()).doesNotContain("plain-token-value");
    }

    @Test
    void create_unknownUser_throws() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(EMAIL, "series-1", "plain", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void matches_comparesTheHashOfThePresentedToken() {
        RememberMeToken token = new RememberMeToken();
        token.setTokenHash(AuthTokens.sha256Hex("valid-token"));

        assertThat(service.matches(token, "valid-token")).isTrue();
        assertThat(service.matches(token, "other-token")).isFalse();
        assertThat(service.matches(token, null)).isFalse();
    }

    @Test
    void rotate_replacesTheHashAndRefreshesLastUsed() {
        RememberMeToken token = new RememberMeToken();
        token.setSeries("series-1");
        token.setTokenHash(AuthTokens.sha256Hex("old-token"));
        token.setLastUsed(LocalDateTime.now().minusDays(1));
        when(repository.findBySeries("series-1")).thenReturn(Optional.of(token));
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        service.rotate("series-1", "new-token");

        assertThat(token.getTokenHash()).isEqualTo(AuthTokens.sha256Hex("new-token"));
        assertThat(token.getLastUsed()).isAfter(before);
        verify(repository).save(token);
    }

    @Test
    void deleteBySeries_removesTheRow() {
        RememberMeToken token = new RememberMeToken();
        token.setSeries("series-1");
        token.setUsername(EMAIL);
        when(repository.findBySeries("series-1")).thenReturn(Optional.of(token));

        service.deleteBySeries("series-1");

        verify(repository).delete(token);
    }

    @Test
    void deleteBySeries_unknownSeries_doesNothing() {
        when(repository.findBySeries("unknown")).thenReturn(Optional.empty());

        service.deleteBySeries("unknown");

        verify(repository, org.mockito.Mockito.never()).delete(any(RememberMeToken.class));
    }

    @Test
    void deleteAllForUser_removesEveryToken() {
        service.deleteAllForUser(EMAIL);

        verify(repository).deleteByUsername(EMAIL);
    }

    @Test
    void deleteAllForUserExcept_keepsTheCurrentSeries() {
        service.deleteAllForUserExcept(EMAIL, "series-1");

        verify(repository).deleteByUsernameAndSeriesNot(EMAIL, "series-1");
    }

    @Test
    void deleteAllForUserExcept_withoutKeptSeries_removesEverything() {
        service.deleteAllForUserExcept(EMAIL, null);

        verify(repository).deleteByUsername(EMAIL);
    }

    @Test
    void deleteExpiredBefore_reportsTheRemovedCount() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(30);
        when(repository.deleteByLastUsedBefore(cutoff)).thenReturn(3L);

        assertThat(service.deleteExpiredBefore(cutoff)).isEqualTo(3L);
    }
}
