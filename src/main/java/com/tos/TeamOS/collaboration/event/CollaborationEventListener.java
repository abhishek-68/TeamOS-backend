package com.tos.TeamOS.collaboration.event;

import com.tos.TeamOS.collaboration.service.ActivityService;
import com.tos.TeamOS.collaboration.service.NotificationService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CollaborationEventListener {

    private final ActivityService activityService;
    private final NotificationService notificationService;

    public CollaborationEventListener(
            ActivityService activityService,
            NotificationService notificationService) {
        this.activityService = activityService;
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onActivity(TeamActivityEvent event) {
        activityService.recordActivity(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotification(TeamNotificationEvent event) {
        notificationService.createNotification(event);
    }
}
