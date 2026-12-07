package com.tos.TeamOS.search.service;

import com.tos.TeamOS.ai.service.AiClient;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.model.ChatMessage;
import com.tos.TeamOS.collaboration.model.ChatMessageType;
import com.tos.TeamOS.collaboration.repository.ChatMessageRepository;
import com.tos.TeamOS.document.model.Document;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.meeting.model.Meeting;
import com.tos.TeamOS.meeting.model.MeetingStatus;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.model.ProjectStatus;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.dto.RagAnswerResponse;
import com.tos.TeamOS.search.dto.RagQuestionRequest;
import com.tos.TeamOS.search.dto.ReindexResponse;
import com.tos.TeamOS.search.dto.SemanticSearchRequest;
import com.tos.TeamOS.search.dto.SemanticSearchResult;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.search.model.KnowledgeVector;
import com.tos.TeamOS.search.repository.KnowledgeVectorRepository;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SemanticSearchServiceImplTest {

    @Mock
    private KnowledgeVectorRepository vectorRepository;
    @Mock
    private AiClient aiClient;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskCommentRepository taskCommentRepository;
    @Mock
    private MeetingRepository meetingRepository;
    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private ChatMessageRepository chatMessageRepository;
    @Mock
    private WorkspaceMemberRepository memberRepository;
    @Mock
    private UserRepository userRepository;

    private SemanticSearchServiceImpl searchService;
    private ObjectMapper objectMapper;
    private HybridEmbeddingService embeddingService;

    private AppUser memberUser;
    private Workspace workspace;
    private Project project;
    private Map<String, KnowledgeVector> store;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        embeddingService = new HybridEmbeddingService(
                objectMapper,
                "",
                "text-embedding-004",
                "https://generativelanguage.googleapis.com/v1beta"
        );
        searchService = new SemanticSearchServiceImpl(
                vectorRepository,
                embeddingService,
                aiClient,
                objectMapper,
                projectRepository,
                taskRepository,
                taskCommentRepository,
                meetingRepository,
                documentRepository,
                chatMessageRepository,
                memberRepository,
                userRepository
        );

        memberUser = new AppUser("Ada Lovelace", "ada@example.com", "hash");
        ReflectionTestUtils.setField(memberUser, "id", 1L);

        workspace = new Workspace();
        workspace.setId(10L);
        workspace.setName("TeamOS Core");
        workspace.setOwner(memberUser);

        project = new Project();
        project.setId(100L);
        project.setName("Billing Revamp");
        project.setDescription("Checkout and Stripe invoice reliability");
        project.setStatus(ProjectStatus.ACTIVE);
        project.setWorkspace(workspace);
        project.setCreatedBy(memberUser);

        store = new ConcurrentHashMap<>();
    }

    @Test
    void reindexWorkspaceIndexesAllSupportedEntities() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(memberUser));
        when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(true);

        Task task = new Task();
        task.setId(201L);
        task.setTitle("Fix Stripe webhook retry");
        task.setDescription("Prevent duplicate invoices during gateway timeout");
        task.setProject(project);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setPriority(TaskPriority.HIGH);
        task.setDueDate(LocalDate.of(2026, 12, 15));

        Meeting meeting = new Meeting();
        meeting.setId(301L);
        meeting.setTitle("Payment Sync");
        meeting.setStatus(MeetingStatus.COMPLETED);
        meeting.setAgenda("Review checkout timeout");
        meeting.setWorkspace(workspace);
        meeting.setProject(project);

        Document document = new Document();
        document.setId(401L);
        document.setTitle("Auth Token RFC");
        document.setTags("auth,jwt");
        document.setContent("Short-lived access tokens for workspace security");
        document.setWorkspace(workspace);

        ChatMessage chat = new ChatMessage();
        chat.setId(501L);
        chat.setWorkspace(workspace);
        chat.setSender(memberUser);
        chat.setType(ChatMessageType.WORKSPACE_CHAT);
        chat.setContent("Deployment window opens at 5 PM");

        when(projectRepository.findByWorkspace_Id(10L)).thenReturn(List.of(project));
        when(taskRepository.findByProject_Workspace_Id(10L)).thenReturn(List.of(task));
        when(taskCommentRepository.findByTask_Project_Workspace_Id(10L)).thenReturn(List.of());
        when(meetingRepository.findByWorkspace_IdOrderByScheduledAtDesc(10L)).thenReturn(List.of(meeting));
        when(documentRepository.searchWorkspaceDocuments(10L, null, null)).thenReturn(List.of(document));
        when(chatMessageRepository.findTop100ByWorkspace_IdAndTypeOrderByCreatedAtDesc(10L, ChatMessageType.WORKSPACE_CHAT))
                .thenReturn(List.of(chat));

        when(vectorRepository.findBySourceTypeAndSourceId(any(), any())).thenReturn(Optional.empty());
        when(vectorRepository.save(any(KnowledgeVector.class))).thenAnswer(inv -> {
            KnowledgeVector kv = inv.getArgument(0);
            kv.setUpdatedAt(LocalDateTime.now());
            store.put(kv.getSourceType() + ":" + kv.getSourceId(), kv);
            return kv;
        });

        ReindexResponse response = searchService.reindexWorkspace(10L, "ada@example.com");

        assertEquals(10L, response.workspaceId());
        assertEquals(5, response.indexedCount());
        assertEquals(HybridEmbeddingService.LOCAL_MODEL_NAME, response.embeddingModel());
        assertEquals(5, store.size());
    }

    @Test
    void semanticSearchRanksRelevantItemsAndRagAskUsesAiOrFallback() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(memberUser));
        when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(true);

        KnowledgeVector billingTask = vector(KnowledgeSourceType.TASK, 201L, 100L,
                "Fix Stripe webhook retry",
                "Task [IN_PROGRESS/HIGH] Fix Stripe webhook retry Prevent duplicate invoice timeout");
        KnowledgeVector authDoc = vector(KnowledgeSourceType.DOCUMENT, 401L, null,
                "Auth Token RFC",
                "Document Auth Token RFC Tags: jwt,security Rotate signing secret every 30 days");

        when(vectorRepository.findByWorkspaceId(10L)).thenReturn(List.of(authDoc, billingTask));

        List<SemanticSearchResult> results = searchService.search(
                10L,
                new SemanticSearchRequest("payment billing invoice failure", null, null, 5),
                "ada@example.com"
        );

        assertFalse(results.isEmpty());
        assertEquals(KnowledgeSourceType.TASK, results.get(0).sourceType());
        assertEquals(201L, results.get(0).sourceId());

        when(aiClient.generateStructuredJson(anyString(), anyString(), eq(SemanticSearchServiceImpl.RagDraft.class)))
                .thenReturn(Optional.empty());

        RagAnswerResponse localRag = searchService.ragAsk(
                10L,
                new RagQuestionRequest("What is happening with billing invoices?", null, 5),
                "ada@example.com"
        );

        assertEquals("local-rag", localRag.provider());
        assertFalse(localRag.sources().isEmpty());
        assertTrue(localRag.answer().contains("[TASK #201]"));

        when(aiClient.generateStructuredJson(anyString(), anyString(), eq(SemanticSearchServiceImpl.RagDraft.class)))
                .thenReturn(Optional.of(new SemanticSearchServiceImpl.RagDraft(
                        "Billing retry work is in progress in [TASK #201].",
                        List.of("Verify Stripe webhook idempotency")
                )));

        RagAnswerResponse geminiRag = searchService.ragAsk(
                10L,
                new RagQuestionRequest("What is happening with billing invoices?", null, 5),
                "ada@example.com"
        );

        assertEquals("gemini-rag", geminiRag.provider());
        assertEquals("Billing retry work is in progress in [TASK #201].", geminiRag.answer());
    }

    @Test
    void nonMemberGetsNotFound() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(memberUser));
        when(memberRepository.existsByWorkspace_IdAndUser_Id(99L, 1L)).thenReturn(false);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> searchService.search(99L, new SemanticSearchRequest("billing", null, null, 5), "ada@example.com")
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    private KnowledgeVector vector(
            KnowledgeSourceType sourceType,
            Long sourceId,
            Long projectId,
            String title,
            String content) {
        KnowledgeVector kv = new KnowledgeVector();
        kv.setWorkspaceId(10L);
        kv.setProjectId(projectId);
        kv.setSourceType(sourceType);
        kv.setSourceId(sourceId);
        kv.setTitle(title);
        kv.setContentChunk(content);
        double[] vec = embeddingService.embedLocal(title + "\n" + content);
        kv.setEmbeddingJson(objectMapper.writeValueAsString(vec));
        kv.setEmbeddingModel(HybridEmbeddingService.LOCAL_MODEL_NAME);
        kv.setUpdatedAt(LocalDateTime.now());
        return kv;
    }
}
