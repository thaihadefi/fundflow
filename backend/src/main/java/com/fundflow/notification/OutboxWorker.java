package com.fundflow.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs on every instance; tests switch it off and call the service directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "fundflow.outbox-worker", havingValue = "true", matchIfMissing = true)
public class OutboxWorker {

    private final NotificationService notifications;

    public OutboxWorker(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Scheduled(fixedDelay = 1000)
    void sendPending() {
        // One transaction per message, so a failure affects only that message.
        while (notifications.sendNext()) {
            // keep going until the outbox is empty
        }
    }
}
