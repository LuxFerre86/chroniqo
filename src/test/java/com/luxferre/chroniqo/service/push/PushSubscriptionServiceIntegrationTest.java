package com.luxferre.chroniqo.service.push;

import com.luxferre.chroniqo.api.dto.PushTestResponse;
import com.luxferre.chroniqo.api.dto.ReminderSettingsDto;
import com.luxferre.chroniqo.model.PushSubscription;
import com.luxferre.chroniqo.repository.PushSubscriptionRepository;
import com.luxferre.chroniqo.service.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Exercises the test-notification delivery over the devices of the current
 * user; three devices with different delivery outcomes are set up.
 */
@SpringBootTest
@Transactional
@WithMockUser("test@gmail.com")
class PushSubscriptionServiceIntegrationTest {

    private static final String SENT_ENDPOINT = "https://push.example/sent";
    private static final String GONE_ENDPOINT = "https://push.example/gone";
    private static final String FAILED_ENDPOINT = "https://push.example/failed";

    @MockitoBean
    private PushSender pushSender;
    @Autowired
    private PushSubscriptionService subscriptionService;
    @Autowired
    private PushSubscriptionRepository subscriptionRepository;
    @Autowired
    private UserService userService;

    @BeforeEach
    void setUp() {
        subscriptionService.subscribe(SENT_ENDPOINT, "p256dh", "auth");
        subscriptionService.subscribe(GONE_ENDPOINT, "p256dh", "auth");
        subscriptionService.subscribe(FAILED_ENDPOINT, "p256dh", "auth");
        when(pushSender.send(any(), any())).thenAnswer(invocation -> {
            String endpoint = ((PushSubscription) invocation.getArgument(0)).getEndpoint();
            if (endpoint.equals(GONE_ENDPOINT)) {
                return PushSender.Result.GONE;
            }
            if (endpoint.equals(FAILED_ENDPOINT)) {
                return PushSender.Result.FAILED;
            }
            return PushSender.Result.SENT;
        });
    }

    @Test
    void sendTest_reportsCountsPerOutcome() {
        PushTestResponse response = subscriptionService.sendTest();

        assertThat(response.sent()).isEqualTo(1);
        assertThat(response.failed()).isEqualTo(1);
        assertThat(response.removed()).isEqualTo(1);
    }

    @Test
    void sendTest_removesGoneSubscriptionAndKeepsOthers() {
        subscriptionService.sendTest();

        assertThat(subscriptionRepository.findByEndpoint(GONE_ENDPOINT)).isEmpty();
        assertThat(subscriptionRepository.findByEndpoint(SENT_ENDPOINT)).isPresent();
        assertThat(subscriptionRepository.findByEndpoint(FAILED_ENDPOINT)).isPresent();
    }

    @Test
    void sendTest_sendsTestTextToEveryDevice() {
        subscriptionService.sendTest();

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(pushSender, times(3)).send(any(), payload.capture());
        assertThat(payload.getAllValues()).allSatisfy(p ->
                assertThat(p).contains("test notification").contains("\"url\":\"/\""));
    }

    @Test
    void sendTest_usesUserLanguage() {
        var user = userService.getCurrentUser();
        user.setLanguage("de");

        subscriptionService.sendTest();

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(pushSender, times(3)).send(any(), payload.capture());
        assertThat(payload.getAllValues()).allSatisfy(p ->
                assertThat(p).contains("Test-Benachrichtigung"));
    }

    @Test
    void settings_weekSummary_defaultsAndRoundTrip() {
        ReminderSettingsDto defaults = subscriptionService.getSettings();
        assertThat(defaults.weekSummaryEnabled()).isFalse();
        assertThat(defaults.weekSummaryTime()).isEqualTo(LocalTime.of(20, 0));

        subscriptionService.updateSettings(new ReminderSettingsDto(
                true, LocalTime.of(9, 0), true, 10, true, LocalTime.of(16, 30)));

        ReminderSettingsDto saved = subscriptionService.getSettings();
        assertThat(saved.weekSummaryEnabled()).isTrue();
        assertThat(saved.weekSummaryTime()).isEqualTo(LocalTime.of(16, 30));
    }
}
