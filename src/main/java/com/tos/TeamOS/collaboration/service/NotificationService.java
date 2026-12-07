package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.collaboration.dto.NotificationResponse;
import com.tos.TeamOS.collaboration.dto.UnreadCountResponse;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;

import java.util.List;

public interface NotificationService {

    NotificationResponse createNotification(TeamNotificationEvent event);

    List<NotificationResponse> getMyNotifications(boolean unreadOnly, String authenticatedEmail);

    UnreadCountResponse getUnreadCount(String authenticatedEmail);

    NotificationResponse markAsRead(Long notificationId, String authenticatedEmail);

    UnreadCountResponse markAllAsRead(String authenticatedEmail);
}
