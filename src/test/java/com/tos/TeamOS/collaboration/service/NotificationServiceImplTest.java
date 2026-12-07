package com.tos.TeamOS.collaboration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.NotificationResponse;
import com.tos.TeamOS.collaboration.dto.UnreadCountResponse;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.Notification;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.collaboration.repository.NotificationRepository;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private SimpMessagingTemplate messagingTemplate;

	private NotificationServiceImpl notificationService;

	private AppUser actor;
	private AppUser recipient;

	@BeforeEach
	void setUp() {
		notificationService = new NotificationServiceImpl(notificationRepository, userRepository, messagingTemplate);

		actor = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		ReflectionTestUtils.setField(actor, "id", 1L);

		recipient = new AppUser("Grace Hopper", "grace@example.com", "hash");
		ReflectionTestUtils.setField(recipient, "id", 2L);
	}

	@Test
	void createNotificationSkipsSelfNotifications() {
		NotificationResponse response = notificationService.createNotification(new TeamNotificationEvent(
				1L, 1L, 10L, 100L, 1000L, NotificationType.TASK_ASSIGNED, "Assigned", "Self"));

		assertNull(response);
	}

	@Test
	void createNotificationSavesAndPushesToRecipientQueue() {
		when(userRepository.findById(2L)).thenReturn(Optional.of(recipient));
		when(userRepository.findById(1L)).thenReturn(Optional.of(actor));
		when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
			Notification saved = inv.getArgument(0);
			saved.setId(90L);
			saved.setCreatedAt(LocalDateTime.now());
			return saved;
		});

		NotificationResponse response = notificationService.createNotification(new TeamNotificationEvent(
				2L, 1L, 10L, 100L, 1000L, NotificationType.TASK_ASSIGNED,
				"Task assigned", "Ada assigned you a task"));

		assertEquals(90L, response.id());
		verify(messagingTemplate).convertAndSendToUser(
				eq("grace@example.com"), eq("/queue/notifications"), eq(response));
	}

	@Test
	void markAsReadAndMarkAllAsReadUpdateState() {
		Notification unread = new Notification();
		unread.setId(91L);
		unread.setRecipient(recipient);
		unread.setActor(actor);
		unread.setType(NotificationType.TASK_COMMENTED);
		unread.setTitle("New comment");
		unread.setMessage("Ada commented");
		unread.setCreatedAt(LocalDateTime.now());

		when(userRepository.findByEmail("grace@example.com")).thenReturn(Optional.of(recipient));
		when(notificationRepository.findByIdAndRecipient_Id(91L, 2L)).thenReturn(Optional.of(unread));

		NotificationResponse read = notificationService.markAsRead(91L, "grace@example.com");
		assertTrue(read.read());

		UnreadCountResponse allRead = notificationService.markAllAsRead("grace@example.com");
		assertEquals(0L, allRead.unreadCount());
		verify(notificationRepository).markAllAsReadByRecipientId(eq(2L), any(LocalDateTime.class));
	}

	@Test
	void getMyNotificationsFiltersUnreadWhenRequested() {
		when(userRepository.findByEmail("grace@example.com")).thenReturn(Optional.of(recipient));
		when(notificationRepository.findTop50ByRecipient_IdAndIsReadFalseOrderByCreatedAtDesc(2L))
				.thenReturn(List.of());

		List<NotificationResponse> list = notificationService.getMyNotifications(true, "grace@example.com");
		assertEquals(0, list.size());
	}
}
