package com.tos.TeamOS.collaboration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.ChatMessageResponse;
import com.tos.TeamOS.collaboration.dto.SendChatMessageRequest;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.ChatMessage;
import com.tos.TeamOS.collaboration.model.ChatMessageType;
import com.tos.TeamOS.collaboration.repository.ChatMessageRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

	@Mock
	private ChatMessageRepository chatMessageRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private SimpMessagingTemplate messagingTemplate;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private ChatServiceImpl chatService;

	private AppUser sender;
	private AppUser recipient;
	private Workspace workspace;

	@BeforeEach
	void setUp() {
		chatService = new ChatServiceImpl(
				chatMessageRepository, memberRepository, userRepository, messagingTemplate, eventPublisher);

		sender = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		ReflectionTestUtils.setField(sender, "id", 1L);

		recipient = new AppUser("Grace Hopper", "grace@example.com", "hash");
		ReflectionTestUtils.setField(recipient, "id", 2L);

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Team");
		workspace.setOwner(sender);
	}

	@Test
	void sendWorkspaceMessageSavesAndBroadcasts() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(sender));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, sender, WorkspaceRole.OWNER)));
		when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> {
			ChatMessage saved = inv.getArgument(0);
			saved.setId(300L);
			saved.setCreatedAt(LocalDateTime.now());
			return saved;
		});

		ChatMessageResponse response = chatService.sendWorkspaceMessage(
				10L, new SendChatMessageRequest("  Hello team! "), "ada@example.com");

		assertEquals(300L, response.id());
		assertEquals("Hello team!", response.content());
		assertEquals(ChatMessageType.WORKSPACE_CHAT, response.type());
		verify(messagingTemplate).convertAndSend(eq("/topic/workspaces/10/chat"), eq(response));
	}

	@Test
	void getWorkspaceMessagesReversesDescendingResultsToChronologicalOrder() {
		ChatMessage newer = new ChatMessage();
		newer.setId(2L);
		newer.setWorkspace(workspace);
		newer.setSender(sender);
		newer.setType(ChatMessageType.WORKSPACE_CHAT);
		newer.setContent("Second");
		newer.setCreatedAt(LocalDateTime.now());

		ChatMessage older = new ChatMessage();
		older.setId(1L);
		older.setWorkspace(workspace);
		older.setSender(recipient);
		older.setType(ChatMessageType.WORKSPACE_CHAT);
		older.setContent("First");
		older.setCreatedAt(LocalDateTime.now().minusMinutes(5));

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(sender));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, sender, WorkspaceRole.OWNER)));
		when(chatMessageRepository.findTop100ByWorkspace_IdAndTypeOrderByCreatedAtDesc(
				10L, ChatMessageType.WORKSPACE_CHAT)).thenReturn(List.of(newer, older));

		List<ChatMessageResponse> messages = chatService.getWorkspaceMessages(10L, "ada@example.com");

		assertEquals(2, messages.size());
		assertEquals("First", messages.get(0).content());
		assertEquals("Second", messages.get(1).content());
	}

	@Test
	void sendDirectMessageRejectsSelfMessage() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(sender));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, sender, WorkspaceRole.OWNER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> chatService.sendDirectMessage(10L, 1L, new SendChatMessageRequest("Hi"), "ada@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void sendDirectMessagePushesToBothUsersAndPublishesNotification() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(sender));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, sender, WorkspaceRole.OWNER)));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, recipient, WorkspaceRole.MEMBER)));
		when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> {
			ChatMessage saved = inv.getArgument(0);
			saved.setId(301L);
			saved.setCreatedAt(LocalDateTime.now());
			return saved;
		});

		ChatMessageResponse response = chatService.sendDirectMessage(
				10L, 2L, new SendChatMessageRequest("Ping"), "ada@example.com");

		assertEquals(ChatMessageType.DIRECT_MESSAGE, response.type());
		assertEquals(2L, response.recipientId());
		verify(messagingTemplate).convertAndSendToUser(
				eq("grace@example.com"), eq("/queue/direct-messages"), eq(response));
		verify(messagingTemplate).convertAndSendToUser(
				eq("ada@example.com"), eq("/queue/direct-messages"), eq(response));
		verify(eventPublisher).publishEvent(any(TeamNotificationEvent.class));
	}

	private static WorkspaceMember membership(Workspace workspace, AppUser user, WorkspaceRole role) {
		WorkspaceMember member = new WorkspaceMember();
		member.setWorkspace(workspace);
		member.setUser(user);
		member.setRole(role);
		member.setJoinedAt(LocalDateTime.now());
		return member;
	}
}
