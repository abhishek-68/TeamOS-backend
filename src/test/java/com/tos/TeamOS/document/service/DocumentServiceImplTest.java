package com.tos.TeamOS.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.document.dto.CreateDocumentRequest;
import com.tos.TeamOS.document.dto.DocumentResponse;
import com.tos.TeamOS.document.dto.DocumentVersionResponse;
import com.tos.TeamOS.document.dto.UpdateDocumentRequest;
import com.tos.TeamOS.document.model.Document;
import com.tos.TeamOS.document.model.DocumentVersion;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.document.repository.DocumentVersionRepository;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class DocumentServiceImplTest {

	@Mock
	private DocumentRepository documentRepository;

	@Mock
	private DocumentVersionRepository versionRepository;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private DocumentServiceImpl documentService;

	private AppUser author;
	private AppUser viewer;
	private Workspace workspace;
	private Document document;

	@BeforeEach
	void setUp() {
		documentService = new DocumentServiceImpl(
				documentRepository, versionRepository, projectRepository,
				memberRepository, userRepository, eventPublisher);

		author = createUser(1L, "Ada Lovelace", "ada@example.com");
		viewer = createUser(2L, "Alan Turing", "alan@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Engineering");
		workspace.setOwner(author);

		document = new Document();
		document.setId(300L);
		document.setWorkspace(workspace);
		document.setCreatedBy(author);
		document.setLastEditedBy(author);
		document.setTitle("Architecture RFC");
		document.setContent("Initial design notes");
		document.setCurrentVersion(1);
		document.setCreatedAt(LocalDateTime.now());
		document.setUpdatedAt(LocalDateTime.now());
	}

	@Test
	void createDocumentSavesVersion1() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(author));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, author, WorkspaceRole.OWNER)));
		when(documentRepository.save(any(Document.class))).thenAnswer(inv -> {
			Document saved = inv.getArgument(0);
			saved.setId(300L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		DocumentResponse response = documentService.createDocument(
				10L,
				new CreateDocumentRequest("  Architecture RFC ", "Initial design notes", "rfc,backend", null, null, null),
				"ada@example.com");

		assertEquals(1, response.currentVersion());
		ArgumentCaptor<DocumentVersion> versionCaptor = ArgumentCaptor.forClass(DocumentVersion.class);
		verify(versionRepository).save(versionCaptor.capture());
		assertEquals(1, versionCaptor.getValue().getVersionNumber());
		assertEquals("Initial version", versionCaptor.getValue().getChangeSummary());
	}

	@Test
	void updateDocumentIncrementsVersionAndCreatesSnapshot() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(author));
		when(documentRepository.findById(300L)).thenReturn(Optional.of(document));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, author, WorkspaceRole.OWNER)));

		DocumentResponse updated = documentService.updateDocument(
				300L,
				new UpdateDocumentRequest(null, "Updated design with WebSockets", null, null, null,
						"Added WebSocket section", null),
				"ada@example.com");

		assertEquals(2, updated.currentVersion());
		ArgumentCaptor<DocumentVersion> versionCaptor = ArgumentCaptor.forClass(DocumentVersion.class);
		verify(versionRepository).save(versionCaptor.capture());
		assertEquals(2, versionCaptor.getValue().getVersionNumber());
		assertEquals("Added WebSocket section", versionCaptor.getValue().getChangeSummary());
	}

	@Test
	void restoreVersionCreatesNewVersionWithOldContent() {
		document.setCurrentVersion(2);
		DocumentVersion v1 = new DocumentVersion();
		v1.setId(1L);
		v1.setDocument(document);
		v1.setVersionNumber(1);
		v1.setTitle("Architecture RFC");
		v1.setContent("Original content");
		v1.setEditedBy(author);
		v1.setCreatedAt(LocalDateTime.now());

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(author));
		when(documentRepository.findById(300L)).thenReturn(Optional.of(document));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, author, WorkspaceRole.OWNER)));
		when(versionRepository.findByDocument_IdAndVersionNumber(300L, 1)).thenReturn(Optional.of(v1));

		DocumentResponse restored = documentService.restoreVersion(300L, 1, "ada@example.com");

		assertEquals(3, restored.currentVersion());
		assertEquals("Original content", restored.content());
	}

	@Test
	void viewerCanReadVersionsButCannotCreateDocument() {
		when(userRepository.findByEmail("alan@example.com")).thenReturn(Optional.of(viewer));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> documentService.createDocument(
						10L, new CreateDocumentRequest("Doc", "Body", null, null, null, null), "alan@example.com"));
		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());

		when(documentRepository.findById(300L)).thenReturn(Optional.of(document));
		when(versionRepository.findByDocument_IdOrderByVersionNumberDesc(300L)).thenReturn(List.of());
		List<DocumentVersionResponse> versions = documentService.getDocumentVersions(300L, "alan@example.com");
		assertEquals(0, versions.size());
	}

	@Test
	void deleteDocumentRemovesVersionsAndDocument() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(author));
		when(documentRepository.findById(300L)).thenReturn(Optional.of(document));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, author, WorkspaceRole.OWNER)));

		documentService.deleteDocument(300L, "ada@example.com");

		verify(versionRepository).deleteByDocumentId(300L);
		verify(documentRepository).delete(document);
	}

	private static AppUser createUser(Long id, String name, String email) {
		AppUser user = new AppUser(name, email, "hash");
		ReflectionTestUtils.setField(user, "id", id);
		return user;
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
