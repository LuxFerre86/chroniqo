package com.luxferre.chroniqo.service.push;

import com.luxferre.chroniqo.config.AppProperties;
import com.luxferre.chroniqo.model.PushSubscription;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.util.EntityUtils;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.Security;

/**
 * {@link PushSender} backed by the {@code web-push} library (VAPID).
 *
 * <p>Sends with the standardized aes128gcm content encoding. The library's
 * {@link PushService#send(Notification)} convenience method still uses the
 * legacy aesgcm encoding, whose {@code Crypto-Key} header carries padded
 * base64 that modern push services (e.g. Google FCM) reject with HTTP 403;
 * see web-push-java issue 216.
 *
 * @author Luxferre86
 * @since 15.11.2026
 */
@Slf4j
@Component
public class WebPushSender implements PushSender {

    private static final int MAX_LOGGED_BODY_LENGTH = 500;
    private static final Encoding PUSH_ENCODING = Encoding.AES128GCM;

    private final PushService pushService;

    public WebPushSender(AppProperties appProperties) {
        AppProperties.PushProperties push = appProperties.getPush();
        PushService service = null;
        if (push.isConfigured()) {
            try {
                if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                    Security.addProvider(new BouncyCastleProvider());
                }
                service = new PushService(push.getVapidPublicKey(), push.getVapidPrivateKey(), push.getSubject());
            } catch (Exception e) {
                log.error("Invalid VAPID configuration - push reminders are disabled", e);
            }
        }
        this.pushService = service;
    }

    @Override
    public boolean isEnabled() {
        return pushService != null;
    }

    @Override
    public Result send(PushSubscription subscription, String jsonPayload) {
        if (!isEnabled()) {
            return Result.FAILED;
        }
        try {
            Notification notification = new Notification(
                    subscription.getEndpoint(), subscription.getP256dh(), subscription.getAuth(),
                    jsonPayload.getBytes(StandardCharsets.UTF_8));
            return interpretResponse(subscription, pushService.send(notification, PUSH_ENCODING));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        } catch (Exception e) {
            log.warn("Sending push notification failed: {}", e.toString());
            return Result.FAILED;
        }
    }

    /**
     * Maps a push service response to a delivery result and logs errors with
     * the push service's error body. Static and package-private so the
     * response handling can be tested without a real push service.
     */
    static Result interpretResponse(PushSubscription subscription, HttpResponse response) {
        int status = response.getStatusLine().getStatusCode();
        if (status == 404 || status == 410) {
            return Result.GONE;
        }
        if (status >= 200 && status < 300) {
            return Result.SENT;
        }
        String body = responseBody(response);
        String host = host(subscription.getEndpoint());
        if (body.isEmpty()) {
            log.warn("Push service answered with status {} for {}", status, host);
        } else {
            log.warn("Push service answered with status {} for {}: {}", status, host, body);
        }
        return Result.FAILED;
    }

    /**
     * Reads the error body of a push service response for diagnostics. The
     * body is whitespace-normalized and truncated so that log lines stay
     * single-line and bounded.
     */
    private static String responseBody(HttpResponse response) {
        HttpEntity entity = response.getEntity();
        if (entity == null) {
            return "";
        }
        try {
            String body = EntityUtils.toString(entity, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
            return body.length() > MAX_LOGGED_BODY_LENGTH ? body.substring(0, MAX_LOGGED_BODY_LENGTH) : body;
        } catch (IOException | RuntimeException e) {
            return "<unreadable: " + e + ">";
        }
    }

    /**
     * Returns the host of the endpoint for log output; the registration token
     * in the path is deliberately not logged.
     */
    private static String host(String endpoint) {
        try {
            return new URI(endpoint).getHost();
        } catch (URISyntaxException e) {
            return "";
        }
    }
}
