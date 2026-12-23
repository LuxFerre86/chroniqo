package com.luxferre.chroniqo.service.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.assertj.core.api.Assertions.assertThat;

class ActiveSessionRegistryTest {

    @Test
    void touch_registersTheSessionForTheUser() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();
        MockHttpSession session = new MockHttpSession();

        registry.touch("user@example.com", session);
        registry.invalidateOthers("user@example.com", "other-session");

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void invalidateOthers_keepsTheCurrentSession() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();
        MockHttpSession current = new MockHttpSession();
        MockHttpSession other = new MockHttpSession();
        registry.touch("user@example.com", current);
        registry.touch("user@example.com", other);

        registry.invalidateOthers("user@example.com", current.getId());

        assertThat(current.isInvalid()).isFalse();
        assertThat(other.isInvalid()).isTrue();
    }

    @Test
    void invalidateAll_invalidatesEverySession() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();
        MockHttpSession first = new MockHttpSession();
        MockHttpSession second = new MockHttpSession();
        registry.touch("user@example.com", first);
        registry.touch("user@example.com", second);

        registry.invalidateAll("user@example.com");

        assertThat(first.isInvalid()).isTrue();
        assertThat(second.isInvalid()).isTrue();
    }

    @Test
    void invalidateOthers_ignoresOtherUsers() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();
        MockHttpSession session = new MockHttpSession();
        registry.touch("user@example.com", session);

        registry.invalidateOthers("other@example.com", null);

        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void sessionDestroyed_removesTheSessionFromTheRegistry() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();
        MockHttpSession session = new MockHttpSession();
        registry.touch("user@example.com", session);

        registry.sessionDestroyed(new jakarta.servlet.http.HttpSessionEvent(session));
        registry.invalidateAll("user@example.com");

        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void touch_withoutSessionOrUser_doesNothing() {
        ActiveSessionRegistry registry = new ActiveSessionRegistry();

        registry.touch(null, new MockHttpSession());
        registry.touch("user@example.com", null);

        registry.invalidateAll("user@example.com");
    }
}
