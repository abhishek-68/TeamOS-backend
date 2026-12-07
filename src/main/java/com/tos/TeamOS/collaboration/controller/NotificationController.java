package com.tos.TeamOS.collaboration.controller;

import com.tos.TeamOS.collaboration.dto.NotificationResponse;
import com.tos.TeamOS.collaboration.dto.UnreadCountResponse;
import com.tos.TeamOS.collaboration.service.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationResponse> getMyNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            Authentication authentication) {
        return notificationService.getMyNotifications(unreadOnly, authentication.getName());
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse getUnreadCount(Authentication authentication) {
        return notificationService.getUnreadCount(authentication.getName());
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markAsRead(
            @PathVariable Long notificationId,
            Authentication authentication) {
        return notificationService.markAsRead(notificationId, authentication.getName());
    }

    @PatchMapping("/read-all")
    public UnreadCountResponse markAllAsRead(Authentication authentication) {
        return notificationService.markAllAsRead(authentication.getName());
    }
}
