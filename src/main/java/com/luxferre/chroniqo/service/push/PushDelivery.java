package com.luxferre.chroniqo.service.push;

import com.luxferre.chroniqo.model.PushSubscription;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends a Web Push payload to all devices of a user and cleans up
 * subscriptions that the push service reports as gone.
 *
 * @author Luxferre86
 * @since 20.12.2026
 */
@Component
@RequiredArgsConstructor
public class PushDelivery {

    private final PushSender pushSender;
    private final PushSubscriptionRepository subscriptionRepository;

    /**
     * Whether a VAPID key pair is configured so that messages can be sent.
     */
    public boolean isEnabled() {
        return pushSender.isEnabled();
    }

    /**
     * Sends the payload to every registered device of the user and removes
     * subscriptions the push service reports as gone.
     *
     * @return the counts of accepted, failed and removed deliveries
     */
    @Transactional
    public DeliveryResult deliver(User user, String jsonPayload) {
        int sent = 0;
        int failed = 0;
        int removed = 0;
        for (PushSubscription subscription : subscriptionRepository.findByUser(user)) {
            switch (pushSender.send(subscription, jsonPayload)) {
                case SENT -> sent++;
                case FAILED -> failed++;
                case GONE -> {
                    subscriptionRepository.delete(subscription);
                    removed++;
                }
            }
        }
        return new DeliveryResult(sent, failed, removed);
    }

    /**
     * Outcome counts of one delivery round over all devices of a user.
     */
    record DeliveryResult(int sent, int failed, int removed) {

        /**
         * Whether at least one device accepted the message.
         */
        boolean anySent() {
            return sent > 0;
        }
    }
}
