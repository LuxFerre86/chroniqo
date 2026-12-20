package com.luxferre.chroniqo.service.push;

import ch.qos.logback.classic.Level;
import com.luxferre.chroniqo.model.PushSubscription;
import com.luxferre.chroniqo.util.LoggingTestUtils;
import org.apache.http.HttpVersion;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.message.BasicStatusLine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test of the Web Push sender's response handling, focusing on the
 * diagnostic log output for failed deliveries.
 */
class WebPushSenderTest {

    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/secret-token-123";

    private LoggingTestUtils logs;

    @BeforeEach
    void setUp() {
        logs = LoggingTestUtils.captureLogsFor(WebPushSender.class);
    }

    @AfterEach
    void tearDown() {
        logs.stop();
    }

    @Test
    void failedResponse_logsStatusHostAndErrorBodyWithoutSecretEndpointToken() {
        WebPushSender.Result result = WebPushSender.interpretResponse(subscription(),
                response(403, "{\"error\":\"UnauthorizedRegistration\"}"));

        assertThat(result).isEqualTo(WebPushSender.Result.FAILED);
        logs.assertContainsAll(Level.WARN, "status 403", "fcm.googleapis.com", "UnauthorizedRegistration");
        logs.assertNotContains(Level.WARN, "secret-token-123");
    }

    @Test
    void failedResponseWithoutBody_logsStatusOnly() {
        WebPushSender.Result result = WebPushSender.interpretResponse(subscription(), response(500, null));

        assertThat(result).isEqualTo(WebPushSender.Result.FAILED);
        logs.assertContainsAll(Level.WARN, "status 500", "fcm.googleapis.com");
    }

    @Test
    void acceptedResponse_isSentWithoutWarning() {
        WebPushSender.Result result = WebPushSender.interpretResponse(subscription(), response(201, null));

        assertThat(result).isEqualTo(WebPushSender.Result.SENT);
        logs.assertCount(Level.WARN, 0);
    }

    @Test
    void goneResponse_isRecognizedWithoutWarning() {
        WebPushSender.Result result = WebPushSender.interpretResponse(subscription(), response(410, null));

        assertThat(result).isEqualTo(WebPushSender.Result.GONE);
        logs.assertCount(Level.WARN, 0);
    }

    @Test
    void longErrorBody_isTruncatedToABoundedLogLine() {
        WebPushSender.interpretResponse(subscription(), response(400, "x".repeat(2000)));

        assertThat(logs.getMessagesAtLevel(Level.WARN)).anySatisfy(message ->
                assertThat(message.length()).isLessThan(600));
    }

    private static PushSubscription subscription() {
        PushSubscription subscription = new PushSubscription();
        subscription.setEndpoint(ENDPOINT);
        subscription.setP256dh("p256dh");
        subscription.setAuth("auth");
        return subscription;
    }

    private static BasicHttpResponse response(int status, String body) {
        BasicHttpResponse response = new BasicHttpResponse(new BasicStatusLine(HttpVersion.HTTP_1_1, status, ""));
        if (body != null) {
            response.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
        }
        return response;
    }
}
