package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.NotificationResponse;
import com.tos.TeamOS.collaboration.dto.UnreadCountResponse;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.Notification;
import com.tos.TeamOS.collaboration.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationServiceImpl(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationResponse createNotification(TeamNotificationEvent event) {
        if (event.recipientId() == null || event.recipientId().equals(event.actorId())) {
            return null;
        }
        AppUser recipient = userRepository.findById(event.recipientId()).orElse(null);
        if (recipient == null) {
            return null;
        }
        AppUser actor = event.actorId() != null ? userRepository.findById(event.actorId()).orElse(null) : null;

        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setActor(actor);
        notification.setWorkspaceId(event.workspaceId());
        notification.setProjectId(event.projectId());
        notification.setTaskId(event.taskId());
        notification.setType(event.type());
        notification.setTitle(event.title());
        notification.setMessage(event.message());

        NotificationResponse response = toResponse(notificationRepository.save(notification));
        messagingTemplate.convertAndSendToUser(recipient.getEmail(), "/queue/notifications", response);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getMyNotifications(boolean unreadOnly, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        List<Notification> list = unreadOnly
                ? notificationRepository.findTop50ByRecipient_IdAndIsReadFalseOrderByCreatedAtDesc(user.getId())
                : notificationRepository.findTop50ByRecipient_IdOrderByCreatedAtDesc(user.getId());

        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        return new UnreadCountResponse(notificationRepository.countByRecipient_IdAndIsReadFalse(user.getId()));
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(Long notificationId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Notification notification = notificationRepository.findByIdAndRecipient_Id(notificationId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now());
        }
        return toResponse(notification);
    }

    @Override
    @Transactional
    public UnreadCountResponse markAllAsRead(String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        notificationRepository.markAllAsReadByRecipientId(user.getId(), LocalDateTime.now());
        return new UnreadCountResponse(0L);
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getRecipient().getId(),
                notification.getActor() != null ? notification.getActor().getId() : null,
                notification.getActor() != null ? notification.getActor().getName() : null,
                notification.getWorkspaceId(),
                notification.getProjectId(),
                notification.getTaskId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.isRead(),
                notification.getReadAt(),
                notification.getCreatedAt()
        );
    }
}
