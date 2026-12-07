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
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.dto.*;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.search.model.KnowledgeVector;
import com.tos.TeamOS.search.repository.KnowledgeVectorRepository;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskComment;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SemanticSearchServiceImpl implements SemanticSearchService {

    private final KnowledgeVectorRepository vectorRepository;
    private final EmbeddingService embeddingService;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TaskCommentRepository taskCommentRepository;
    private final MeetingRepository meetingRepository;
    private final DocumentRepository documentRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;

    public SemanticSearchServiceImpl(
            KnowledgeVectorRepository vectorRepository,
            EmbeddingService embeddingService,
            AiClient aiClient,
            ObjectMapper objectMapper,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            TaskCommentRepository taskCommentRepository,
            MeetingRepository meetingRepository,
            DocumentRepository documentRepository,
            ChatMessageRepository chatMessageRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository) {
        this.vectorRepository = vectorRepository;
        this.embeddingService = embeddingService;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.taskCommentRepository = taskCommentRepository;
        this.meetingRepository = meetingRepository;
        this.documentRepository = documentRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void indexEntity(
            Long workspaceId,
            Long projectId,
            KnowledgeSourceType sourceType,
            Long sourceId,
            String title,
            String content) {
        if (workspaceId == null || sourceType == null || sourceId == null) return;
        String cleanTitle = truncate(safeText(title, sourceType.name()), 250);
        String cleanContent = safeText(content, cleanTitle);
        upsertVector(workspaceId, projectId, sourceType, sourceId, cleanTitle, cleanContent);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void removeEntity(KnowledgeSourceType sourceType, Long sourceId) {
        if (sourceType == null || sourceId == null) return;
        vectorRepository.deleteBySourceTypeAndSourceId(sourceType, sourceId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void removeWorkspaceVectors(Long workspaceId) {
        if (workspaceId == null) return;
        vectorRepository.deleteByWorkspaceId(workspaceId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void removeProjectVectors(Long projectId) {
        if (projectId == null) return;
        vectorRepository.deleteBySourceTypeAndSourceId(KnowledgeSourceType.PROJECT, projectId);
        vectorRepository.deleteByProjectIdAndSourceTypeIn(
                projectId,
                List.of(KnowledgeSourceType.TASK, KnowledgeSourceType.TASK_COMMENT)
        );
    }

    @Override
    @Transactional
    public ReindexResponse reindexWorkspace(Long workspaceId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        requireMembership(workspaceId, user.getId());

        int count = 0;
        String lastModel = HybridEmbeddingService.LOCAL_MODEL_NAME;

        for (Project p : projectRepository.findByWorkspace_Id(workspaceId)) {
            String text = "Project " + p.getName() + " [" + p.getStatus() + "] " + safeText(p.getDescription(), "");
            lastModel = upsertVector(workspaceId, p.getId(), KnowledgeSourceType.PROJECT, p.getId(), p.getName(), text);
            count++;
        }

        for (Task t : taskRepository.findByProject_Workspace_Id(workspaceId)) {
            String assignee = t.getAssignee() != null ? t.getAssignee().getName() : "Unassigned";
            String text = "Task [" + t.getStatus() + "/" + t.getPriority() + "] " + t.getTitle()
                    + " Assignee: " + assignee + " Due: " + t.getDueDate() + " " + safeText(t.getDescription(), "");
            lastModel = upsertVector(workspaceId, t.getProject().getId(), KnowledgeSourceType.TASK, t.getId(), t.getTitle(), text);
            count++;
        }

        for (TaskComment c : taskCommentRepository.findByTask_Project_Workspace_Id(workspaceId)) {
            String title = "Comment on " + c.getTask().getTitle();
            String text = c.getAuthor().getName() + " commented on " + c.getTask().getTitle() + ": " + c.getContent();
            lastModel = upsertVector(workspaceId, c.getTask().getProject().getId(),
                    KnowledgeSourceType.TASK_COMMENT, c.getId(), title, text);
            count++;
        }

        for (Meeting m : meetingRepository.findByWorkspace_IdOrderByScheduledAtDesc(workspaceId)) {
            Long projId = m.getProject() != null ? m.getProject().getId() : null;
            String text = "Meeting [" + m.getStatus() + "] " + m.getTitle()
                    + " Agenda: " + safeText(m.getAgenda(), "")
                    + " Notes: " + safeText(m.getNotes(), "")
                    + " Outcomes: " + safeText(m.getOutcomes(), "");
            lastModel = upsertVector(workspaceId, projId, KnowledgeSourceType.MEETING, m.getId(), m.getTitle(), text);
            count++;
        }

        for (Document d : documentRepository.searchWorkspaceDocuments(workspaceId, null, null)) {
            Long projId = d.getProject() != null ? d.getProject().getId() : null;
            String text = "Document " + d.getTitle() + " Tags: " + safeText(d.getTags(), "") + " " + d.getContent();
            lastModel = upsertVector(workspaceId, projId, KnowledgeSourceType.DOCUMENT, d.getId(), d.getTitle(), text);
            count++;
        }

        for (ChatMessage msg : chatMessageRepository.findTop100ByWorkspace_IdAndTypeOrderByCreatedAtDesc(
                workspaceId, ChatMessageType.WORKSPACE_CHAT)) {
            String title = "Chat from " + msg.getSender().getName();
            String text = msg.getSender().getName() + " in team chat: " + msg.getContent();
            lastModel = upsertVector(workspaceId, null, KnowledgeSourceType.CHAT_MESSAGE, msg.getId(), title, text);
            count++;
        }

        return new ReindexResponse(workspaceId, count, lastModel);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SemanticSearchResult> search(
            Long workspaceId,
            SemanticSearchRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        requireMembership(workspaceId, user.getId());

        int limit = request.limit() != null ? request.limit() : 10;
        List<KnowledgeVector> candidates = fetchCandidates(workspaceId, request.projectId(), request.sourceTypes());
        if (candidates.isEmpty()) {
            return List.of();
        }

        EmbeddingService.EmbeddingResult queryEmbedding = embeddingService.embed(request.query());
        double[] localQueryVector = embeddingService.embedLocal(request.query());
        Set<String> queryTerms = extractQueryTerms(request.query());

        List<SemanticSearchResult> scored = new ArrayList<>();
        for (KnowledgeVector kv : candidates) {
            double[] storedVec = parseEmbedding(kv.getEmbeddingJson());
            double vectorScore;
            if (storedVec != null && storedVec.length == queryEmbedding.vector().length) {
                vectorScore = embeddingService.cosineSimilarity(queryEmbedding.vector(), storedVec);
            } else {
                double[] fallbackVec = embeddingService.embedLocal(kv.getTitle() + " " + kv.getContentChunk());
                vectorScore = embeddingService.cosineSimilarity(localQueryVector, fallbackVec);
            }

            double lexicalBoost = computeLexicalOverlap(queryTerms, kv.getTitle() + " " + kv.getContentChunk());
            double finalScore = Math.min(1.0, Math.max(0.0, (vectorScore * 0.75) + (lexicalBoost * 0.25)));

            if (finalScore >= 0.08) {
                scored.add(new SemanticSearchResult(
                        kv.getSourceType(),
                        kv.getSourceId(),
                        kv.getProjectId(),
                        kv.getTitle(),
                        truncate(kv.getContentChunk(), 260),
                        Math.round(finalScore * 1000.0) / 1000.0,
                        kv.getEmbeddingModel(),
                        kv.getUpdatedAt()
                ));
            }
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(SemanticSearchResult::similarityScore).reversed())
                .limit(limit)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RagAnswerResponse ragAsk(
            Long workspaceId,
            RagQuestionRequest request,
            String authenticatedEmail) {

        int topK = request.topK() != null ? request.topK() : 8;
        List<SemanticSearchResult> sources = search(
                workspaceId,
                new SemanticSearchRequest(request.question(), request.projectId(), null, topK),
                authenticatedEmail
        );

        String embeddingModel = sources.isEmpty()
                ? embeddingService.embed(request.question()).model()
                : sources.get(0).embeddingModel();

        if (sources.isEmpty()) {
            return new RagAnswerResponse(
                    "local-rag",
                    embeddingModel,
                    "No matching indexed context was found for \"" + request.question()
                            + "\". Try clicking Reindex Workspace or creating tasks/documents/discussions first.",
                    List.of(),
                    List.of("Run POST /api/v1/workspaces/" + workspaceId + "/search/reindex to index all workspace content.")
            );
        }

        StringBuilder retrievedContext = new StringBuilder();
        for (SemanticSearchResult s : sources) {
            retrievedContext.append("[").append(s.sourceType()).append(" #").append(s.sourceId())
                    .append(" | score=").append(s.similarityScore()).append("] ")
                    .append(s.title()).append(" -> ").append(s.snippet()).append("\n");
        }

        String systemPrompt = """
                You are TeamPilot RAG Assistant. Answer the user's question accurately using ONLY the retrieved workspace knowledge sources.
                Cite sources like [TASK #12] or [DOCUMENT #3] in your answer.
                Respond strictly as JSON with keys:
                answer (string), suggestedNextSteps (array of strings).
                """;

        Optional<RagDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Retrieved Context:\n" + retrievedContext + "\n\nQuestion: " + request.question(),
                RagDraft.class
        );

        if (live.isPresent()) {
            RagDraft draft = live.get();
            return new RagAnswerResponse(
                    "gemini-rag",
                    embeddingModel,
                    safeText(draft.answer(), buildLocalRagAnswer(request.question(), sources)),
                    sources,
                    (draft.suggestedNextSteps() != null && !draft.suggestedNextSteps().isEmpty())
                            ? draft.suggestedNextSteps()
                            : List.of("Open the cited items above for full details.")
            );
        }

        return new RagAnswerResponse(
                "local-rag",
                embeddingModel,
                buildLocalRagAnswer(request.question(), sources),
                sources,
                List.of("Review the top cited sources or enable GEMINI_API_KEY for generative synthesis.")
        );
    }

    private String upsertVector(
            Long workspaceId,
            Long projectId,
            KnowledgeSourceType sourceType,
            Long sourceId,
            String title,
            String content) {

        String combined = title + "\n" + content;
        EmbeddingService.EmbeddingResult embedding = embeddingService.embed(combined);
        String embeddingJson = serializeVector(embedding.vector());

        KnowledgeVector entity = vectorRepository.findBySourceTypeAndSourceId(sourceType, sourceId)
                .orElseGet(KnowledgeVector::new);
        entity.setWorkspaceId(workspaceId);
        entity.setProjectId(projectId);
        entity.setSourceType(sourceType);
        entity.setSourceId(sourceId);
        entity.setTitle(truncate(title, 250));
        entity.setContentChunk(truncate(content, 8000));
        entity.setEmbeddingJson(embeddingJson);
        entity.setEmbeddingModel(embedding.model());

        vectorRepository.save(entity);
        return embedding.model();
    }

    private List<KnowledgeVector> fetchCandidates(
            Long workspaceId, Long projectId, List<KnowledgeSourceType> sourceTypes) {
        List<KnowledgeVector> list = projectId != null
                ? vectorRepository.findByWorkspaceIdAndProjectId(workspaceId, projectId)
                : (sourceTypes != null && !sourceTypes.isEmpty())
                        ? vectorRepository.findByWorkspaceIdAndSourceTypeIn(workspaceId, sourceTypes)
                        : vectorRepository.findByWorkspaceId(workspaceId);

        if (projectId != null && sourceTypes != null && !sourceTypes.isEmpty()) {
            Set<KnowledgeSourceType> allowed = Set.copyOf(sourceTypes);
            return list.stream().filter(kv -> allowed.contains(kv.getSourceType())).toList();
        }
        return list;
    }

    private String serializeVector(double[] vec) {
        try {
            return objectMapper.writeValueAsString(vec);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private double[] parseEmbedding(String json) {
        try {
            return objectMapper.readValue(json, double[].class);
        } catch (Exception ex) {
            return null;
        }
    }

    private Set<String> extractQueryTerms(String query) {
        return Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> w.length() >= 3)
                .collect(Collectors.toSet());
    }

    private double computeLexicalOverlap(Set<String> queryTerms, String text) {
        if (queryTerms.isEmpty() || text == null) return 0.0;
        String lower = text.toLowerCase(Locale.ROOT);
        long hits = queryTerms.stream().filter(lower::contains).count();
        return (double) hits / queryTerms.size();
    }

    private String buildLocalRagAnswer(String question, List<SemanticSearchResult> sources) {
        String topCitations = sources.stream()
                .limit(4)
                .map(s -> "[" + s.sourceType() + " #" + s.sourceId() + "] " + s.title() + ": " + truncate(s.snippet(), 120))
                .collect(Collectors.joining(" | "));
        return "Based on " + sources.size() + " retrieved workspace knowledge item(s) matching \"" + question + "\": " + topCitations;
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private void requireMembership(Long workspaceId, Long userId) {
        if (!memberRepository.existsByWorkspace_IdAndUser_Id(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found");
        }
    }

    private String safeText(String text, String fallback) {
        return (text != null && !text.isBlank()) ? text.trim() : fallback;
    }

    private String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }

    record RagDraft(String answer, List<String> suggestedNextSteps) {}
}
