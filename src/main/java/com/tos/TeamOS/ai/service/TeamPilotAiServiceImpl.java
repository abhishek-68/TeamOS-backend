package com.tos.TeamOS.ai.service;

import com.tos.TeamOS.ai.dto.*;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.document.model.Document;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.meeting.model.Meeting;
import com.tos.TeamOS.meeting.model.MeetingActionItem;
import com.tos.TeamOS.meeting.model.MeetingAttendee;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class TeamPilotAiServiceImpl implements TeamPilotAiService {

    private static final String PROVIDER_GEMINI = "gemini";
    private static final String PROVIDER_LOCAL = "local-heuristic";

    private final AiClient aiClient;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingAttendeeRepository attendeeRepository;
    private final MeetingActionItemRepository actionItemRepository;
    private final DocumentRepository documentRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;

    public TeamPilotAiServiceImpl(
            AiClient aiClient,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            MeetingRepository meetingRepository,
            MeetingAttendeeRepository attendeeRepository,
            MeetingActionItemRepository actionItemRepository,
            DocumentRepository documentRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository) {
        this.aiClient = aiClient;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.meetingRepository = meetingRepository;
        this.attendeeRepository = attendeeRepository;
        this.actionItemRepository = actionItemRepository;
        this.documentRepository = documentRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectInsightsResponse analyzeProject(Long projectId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = findProjectOrThrow(projectId);
        getMembership(project.getWorkspace().getId(), user.getId());

        List<Task> tasks = taskRepository.findByProject_Id(projectId);
        LocalDate today = LocalDate.now();

        int total = tasks.size();
        int todo = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.TODO).count();
        int inProgress = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        int inReview = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_REVIEW).count();
        int done = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.DONE).count();
        int completionPct = total == 0 ? 0 : (done * 100) / total;

        List<AiTaskHighlight> atRisk = new ArrayList<>();
        int overdueCount = 0;
        int unassignedHighCount = 0;

        for (Task task : tasks) {
            if (task.getStatus() == TaskStatus.DONE) continue;
            boolean isOverdue = task.getDueDate() != null && task.getDueDate().isBefore(today);
            boolean isDueSoon = task.getDueDate() != null
                    && !task.getDueDate().isBefore(today)
                    && !task.getDueDate().isAfter(today.plusDays(2));
            boolean isHighOrUrgent = task.getPriority() == TaskPriority.HIGH || task.getPriority() == TaskPriority.URGENT;
            boolean isUnassigned = task.getAssignee() == null;

            if (isOverdue) overdueCount++;
            if (isHighOrUrgent && isUnassigned) unassignedHighCount++;

            if (isOverdue || (isHighOrUrgent && isUnassigned) || isDueSoon) {
                String reason = isOverdue
                        ? "Overdue (due " + task.getDueDate() + ")"
                        : (isHighOrUrgent && isUnassigned)
                                ? "Unassigned " + task.getPriority() + " priority task"
                                : "Due soon (" + task.getDueDate() + ")";
                atRisk.add(new AiTaskHighlight(
                        task.getId(), task.getTitle(), task.getStatus(), task.getPriority(), task.getDueDate(), reason));
            }
        }

        String context = buildProjectContext(project, tasks, List.of(), List.of());
        String systemPrompt = """
                You are TeamPilot AI, an engineering project manager assistant.
                Respond strictly as JSON with keys:
                executiveSummary (string), risks (array of strings), recommendedActions (array of strings).
                """;

        Optional<ProjectDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Analyze this project and provide executiveSummary, top risks, and concrete next actions:\n" + context,
                ProjectDraft.class);

        if (live.isPresent()) {
            ProjectDraft draft = live.get();
            return new ProjectInsightsResponse(
                    PROVIDER_GEMINI,
                    project.getId(),
                    project.getName(),
                    project.getStatus(),
                    total, todo, inProgress, inReview, done, overdueCount, unassignedHighCount, completionPct,
                    safeText(draft.executiveSummary(), buildLocalProjectSummary(project, total, done, overdueCount, completionPct)),
                    nonEmptyList(draft.risks(), buildLocalRisks(project, tasks, overdueCount, unassignedHighCount, inReview, today)),
                    atRisk,
                    nonEmptyList(draft.recommendedActions(), buildLocalActions(total, overdueCount, unassignedHighCount, inReview, todo))
            );
        }

        return new ProjectInsightsResponse(
                PROVIDER_LOCAL,
                project.getId(),
                project.getName(),
                project.getStatus(),
                total, todo, inProgress, inReview, done, overdueCount, unassignedHighCount, completionPct,
                buildLocalProjectSummary(project, total, done, overdueCount, completionPct),
                buildLocalRisks(project, tasks, overdueCount, unassignedHighCount, inReview, today),
                atRisk,
                buildLocalActions(total, overdueCount, unassignedHighCount, inReview, todo)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AiAnswerResponse askProjectQuestion(
            Long projectId,
            AiQuestionRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = findProjectOrThrow(projectId);
        Long workspaceId = project.getWorkspace().getId();
        getMembership(workspaceId, user.getId());

        List<Task> tasks = taskRepository.findByProject_Id(projectId);
        List<Meeting> meetings = meetingRepository.findByWorkspace_IdAndProject_IdOrderByScheduledAtDesc(workspaceId, projectId);
        List<Document> documents = documentRepository.searchWorkspaceDocuments(workspaceId, projectId, null);

        String context = buildProjectContext(project, tasks, meetings, documents);
        String systemPrompt = """
                You are TeamPilot AI answering questions strictly from the supplied project context.
                Respond strictly as JSON with keys:
                answer (string), referencedTaskIds (array of integers), suggestedNextSteps (array of strings).
                """;

        Optional<QuestionDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Context:\n" + context + "\n\nQuestion: " + request.question(),
                QuestionDraft.class);

        if (live.isPresent()) {
            QuestionDraft draft = live.get();
            return new AiAnswerResponse(
                    PROVIDER_GEMINI,
                    safeText(draft.answer(), "I reviewed the project data, please check the referenced tasks."),
                    draft.referencedTaskIds() != null ? draft.referencedTaskIds() : List.of(),
                    draft.suggestedNextSteps() != null ? draft.suggestedNextSteps() : List.of()
            );
        }

        return buildLocalAnswer(project, tasks, meetings, documents, request.question());
    }

    @Override
    @Transactional
    public MeetingSummaryResponse summarizeMeeting(
            Long meetingId,
            SummarizeMeetingRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
        Long workspaceId = meeting.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());

        boolean createActionItems = request != null && request.createActionItems();
        if (createActionItems && membership.getRole() == WorkspaceRole.VIEWER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewers cannot create meeting action items");
        }

        List<MeetingAttendee> attendees = attendeeRepository.findByMeeting_IdOrderByAddedAtAsc(meetingId);
        List<WorkspaceMember> workspaceMembers = memberRepository.findByWorkspace_Id(workspaceId);

        String meetingContext = buildMeetingContext(meeting, attendees);
        String systemPrompt = """
                You are TeamPilot AI, a meeting assistant.
                Respond strictly as JSON with keys:
                summary (string), keyDecisions (array of strings),
                actionItems (array of objects with keys: title, assigneeName, daysUntilDue, rationale).
                """;

        Optional<MeetingDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Summarize this meeting and extract concrete action items:\n" + meetingContext,
                MeetingDraft.class);

        String provider = PROVIDER_LOCAL;
        String summary;
        List<String> keyDecisions;
        List<ExtractedActionItem> extracted;

        if (live.isPresent()) {
            provider = PROVIDER_GEMINI;
            MeetingDraft draft = live.get();
            summary = safeText(draft.summary(), buildLocalMeetingSummary(meeting, attendees));
            keyDecisions = nonEmptyList(draft.keyDecisions(), extractLocalDecisions(meeting));
            extracted = mapDraftActionItems(draft.actionItems(), workspaceMembers);
            if (extracted.isEmpty()) {
                extracted = extractLocalActionItems(meeting, workspaceMembers);
            }
        } else {
            summary = buildLocalMeetingSummary(meeting, attendees);
            keyDecisions = extractLocalDecisions(meeting);
            extracted = extractLocalActionItems(meeting, workspaceMembers);
        }

        int createdCount = 0;
        if (createActionItems) {
            for (ExtractedActionItem item : extracted) {
                MeetingActionItem entity = new MeetingActionItem();
                entity.setMeeting(meeting);
                entity.setTitle(truncate(item.title(), 250));
                if (item.suggestedAssigneeId() != null) {
                    workspaceMembers.stream()
                            .map(WorkspaceMember::getUser)
                            .filter(u -> u.getId().equals(item.suggestedAssigneeId()))
                            .findFirst()
                            .ifPresent(entity::setAssignee);
                }
                entity.setDueDate(item.suggestedDueDate());
                entity.setCompleted(false);
                actionItemRepository.save(entity);
                createdCount++;
            }
        }

        return new MeetingSummaryResponse(
                provider,
                meeting.getId(),
                meeting.getTitle(),
                summary,
                keyDecisions,
                extracted,
                createdCount
        );
    }

    @Override
    @Transactional(readOnly = true)
    public TaskSuggestionResponse suggestTask(
            Long projectId,
            TaskSuggestionRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = findProjectOrThrow(projectId);
        getMembership(project.getWorkspace().getId(), user.getId());

        List<Task> existingTasks = taskRepository.findByProject_Id(projectId);
        String context = buildProjectContext(project, existingTasks, List.of(), List.of());

        String systemPrompt = """
                You are TeamPilot AI, a technical task-planning assistant.
                Respond strictly as JSON with keys:
                suggestedTitle (string), suggestedDescription (string),
                recommendedPriority (one of: LOW, MEDIUM, HIGH, URGENT),
                daysUntilDue (integer, 1 to 30),
                suggestedSubtasks (array of 3-5 short strings),
                reasoning (string).
                """;

        Optional<TaskSuggestDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Project context:\n" + context + "\n\nUser request for new task: " + request.prompt(),
                TaskSuggestDraft.class);

        if (live.isPresent()) {
            TaskSuggestDraft draft = live.get();
            TaskPriority priority = parsePriority(draft.recommendedPriority(), inferPriority(request.prompt()));
            int days = draft.daysUntilDue() != null && draft.daysUntilDue() >= 1 ? Math.min(draft.daysUntilDue(), 60) : 7;
            return new TaskSuggestionResponse(
                    PROVIDER_GEMINI,
                    safeText(draft.suggestedTitle(), capitalizeFirst(truncate(request.prompt().trim(), 120))),
                    safeText(draft.suggestedDescription(), "Scope and deliver: " + request.prompt().trim()),
                    priority,
                    LocalDate.now().plusDays(days),
                    nonEmptyList(draft.suggestedSubtasks(), buildLocalSubtaskSteps(request.prompt())),
                    safeText(draft.reasoning(), "Generated from project workload and task description.")
            );
        }

        TaskPriority inferred = inferPriority(request.prompt());
        int defaultDays = switch (inferred) {
            case URGENT -> 2;
            case HIGH -> 5;
            case MEDIUM -> 7;
            case LOW -> 14;
        };
        return new TaskSuggestionResponse(
                PROVIDER_LOCAL,
                capitalizeFirst(truncate(request.prompt().trim(), 120)),
                "Implement and verify: " + request.prompt().trim() + "\n\nAcceptance Criteria:\n- Unit & API tests pass\n- Code reviewed and documented",
                inferred,
                LocalDate.now().plusDays(defaultDays),
                buildLocalSubtaskSteps(request.prompt()),
                "Recommended " + inferred + " priority and " + defaultDays + "-day deadline based on task urgency signals."
        );
    }

    @Override
    @Transactional
    public TaskBreakdownResponse breakdownTask(
            Long taskId,
            BreakdownTaskRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found"));
        WorkspaceMember membership = getMembership(task.getProject().getWorkspace().getId(), user.getId());

        boolean createSubtasks = request != null && request.createSubtasks();
        if (createSubtasks && membership.getRole() == WorkspaceRole.VIEWER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewers cannot create subtasks");
        }

        String systemPrompt = """
                You are TeamPilot AI. Break the task into 3 to 5 clear, actionable subtasks.
                Respond strictly as JSON with keys:
                suggestedSubtasks (array of strings), reasoning (string).
                """;

        Optional<BreakdownDraft> live = aiClient.generateStructuredJson(
                systemPrompt,
                "Task Title: " + task.getTitle() + "\nDescription: " + safeText(task.getDescription(), "None"),
                BreakdownDraft.class);

        String provider = PROVIDER_LOCAL;
        List<String> steps;
        String reasoning;

        if (live.isPresent()) {
            provider = PROVIDER_GEMINI;
            BreakdownDraft draft = live.get();
            steps = nonEmptyList(draft.suggestedSubtasks(), buildLocalSubtaskSteps(task.getTitle()));
            reasoning = safeText(draft.reasoning(), "Broken down into sequential implementation milestones.");
        } else {
            steps = buildLocalSubtaskSteps(task.getTitle() + " " + safeText(task.getDescription(), ""));
            reasoning = "Broken down into design, implementation, testing, and verification subtasks.";
        }

        List<Long> createdIds = new ArrayList<>();
        if (createSubtasks) {
            for (String step : steps) {
                Task subtask = new Task();
                subtask.setTitle(truncate(step, 200));
                subtask.setProject(task.getProject());
                subtask.setCreatedBy(user);
                subtask.setParentTask(task);
                subtask.setStatus(TaskStatus.TODO);
                subtask.setPriority(task.getPriority());
                subtask.setDueDate(task.getDueDate());
                Task saved = taskRepository.save(subtask);
                createdIds.add(saved.getId());
            }
        }

        return new TaskBreakdownResponse(
                provider,
                task.getId(),
                task.getTitle(),
                steps,
                createdIds,
                reasoning
        );
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private WorkspaceMember getMembership(Long workspaceId, Long userId) {
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found"));
    }

    private Project findProjectOrThrow(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
    }

    private String buildProjectContext(
            Project project, List<Task> tasks, List<Meeting> meetings, List<Document> documents) {
        StringBuilder sb = new StringBuilder();
        sb.append("Project: ").append(project.getName())
                .append(" (status=").append(project.getStatus())
                .append(", dueDate=").append(project.getDueDate()).append(")\n");
        if (project.getDescription() != null) {
            sb.append("Description: ").append(project.getDescription()).append("\n");
        }
        sb.append("Tasks (").append(tasks.size()).append("):\n");
        for (Task t : tasks.stream().limit(40).toList()) {
            sb.append("- #").append(t.getId()).append(" [").append(t.getStatus()).append("/")
                    .append(t.getPriority()).append("] ").append(t.getTitle())
                    .append(" | assignee=").append(t.getAssignee() != null ? t.getAssignee().getName() : "Unassigned")
                    .append(" | due=").append(t.getDueDate()).append("\n");
        }
        if (!meetings.isEmpty()) {
            sb.append("Recent Meetings:\n");
            for (Meeting m : meetings.stream().limit(5).toList()) {
                sb.append("- ").append(m.getTitle()).append(" (").append(m.getStatus()).append("): ")
                        .append(safeText(m.getOutcomes(), safeText(m.getNotes(), ""))).append("\n");
            }
        }
        if (!documents.isEmpty()) {
            sb.append("Documents:\n");
            for (Document d : documents.stream().limit(5).toList()) {
                sb.append("- ").append(d.getTitle()).append(" (v").append(d.getCurrentVersion()).append(")\n");
            }
        }
        return sb.toString();
    }

    private String buildMeetingContext(Meeting meeting, List<MeetingAttendee> attendees) {
        String attendeeList = attendees.stream()
                .map(a -> a.getUser().getName() + " (" + a.getStatus() + ")")
                .collect(Collectors.joining(", "));
        return "Title: " + meeting.getTitle() + "\n"
                + "Status: " + meeting.getStatus() + "\n"
                + "Scheduled: " + meeting.getScheduledAt() + "\n"
                + "Attendees: " + attendeeList + "\n"
                + "Agenda:\n" + safeText(meeting.getAgenda(), "None") + "\n"
                + "Notes:\n" + safeText(meeting.getNotes(), "None") + "\n"
                + "Outcomes:\n" + safeText(meeting.getOutcomes(), "None");
    }

    private String buildLocalProjectSummary(Project project, int total, int done, int overdue, int completionPct) {
        if (total == 0) {
            return "Project \"" + project.getName() + "\" is currently in " + project.getStatus()
                    + " status with no tasks created yet.";
        }
        return "Project \"" + project.getName() + "\" (" + project.getStatus() + ") is " + completionPct
                + "% complete (" + done + "/" + total + " tasks done"
                + (overdue > 0 ? ", " + overdue + " overdue" : ", 0 overdue") + ").";
    }

    private List<String> buildLocalRisks(
            Project project, List<Task> tasks, int overdue, int unassignedHigh, int inReview, LocalDate today) {
        List<String> risks = new ArrayList<>();
        if (overdue > 0) {
            risks.add(overdue + " task(s) have passed their due date and remain unfinished.");
        }
        if (unassignedHigh > 0) {
            risks.add(unassignedHigh + " HIGH/URGENT priority task(s) have no assignee.");
        }
        if (inReview >= 3) {
            risks.add(inReview + " tasks are waiting in IN_REVIEW, indicating a potential review bottleneck.");
        }
        if (project.getDueDate() != null && project.getDueDate().isBefore(today.plusDays(5))
                && tasks.stream().anyMatch(t -> t.getStatus() != TaskStatus.DONE)) {
            risks.add("Project due date (" + project.getDueDate() + ") is approaching with open tasks remaining.");
        }
        if (risks.isEmpty()) {
            risks.add("No critical schedule or assignment risks detected right now.");
        }
        return risks;
    }

    private List<String> buildLocalActions(int total, int overdue, int unassignedHigh, int inReview, int todo) {
        List<String> actions = new ArrayList<>();
        if (total == 0) {
            actions.add("Break the project scope into initial tasks and assign owners.");
            return actions;
        }
        if (overdue > 0) {
            actions.add("Review overdue tasks first and either reprioritize or update target deadlines.");
        }
        if (unassignedHigh > 0) {
            actions.add("Assign owners to all unassigned HIGH and URGENT tasks.");
        }
        if (inReview > 0) {
            actions.add("Clear the " + inReview + " task(s) in IN_REVIEW to unlock completion.");
        }
        if (todo > 0) {
            actions.add("Pull top-priority TODO items into IN_PROGRESS for the current cycle.");
        }
        if (actions.isEmpty()) {
            actions.add("All tasks are complete — review deliverables and mark the project COMPLETED.");
        }
        return actions;
    }

    private AiAnswerResponse buildLocalAnswer(
            Project project, List<Task> tasks, List<Meeting> meetings, List<Document> documents, String question) {
        String lowerQ = question.toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now();

        List<Task> matched;
        if (lowerQ.contains("overdue") || lowerQ.contains("delay") || lowerQ.contains("late")) {
            matched = tasks.stream()
                    .filter(t -> t.getStatus() != TaskStatus.DONE && t.getDueDate() != null && t.getDueDate().isBefore(today))
                    .toList();
        } else if (lowerQ.contains("unassigned")) {
            matched = tasks.stream().filter(t -> t.getAssignee() == null && t.getStatus() != TaskStatus.DONE).toList();
        } else if (lowerQ.contains("urgent") || lowerQ.contains("high")) {
            matched = tasks.stream()
                    .filter(t -> t.getPriority() == TaskPriority.URGENT || t.getPriority() == TaskPriority.HIGH)
                    .toList();
        } else {
            List<String> keywords = Arrays.stream(lowerQ.split("\\W+"))
                    .filter(w -> w.length() >= 3)
                    .toList();
            matched = tasks.stream()
                    .filter(t -> keywords.stream().anyMatch(k ->
                            t.getTitle().toLowerCase(Locale.ROOT).contains(k)
                                    || safeText(t.getDescription(), "").toLowerCase(Locale.ROOT).contains(k)))
                    .toList();
        }

        List<Long> refIds = matched.stream().map(Task::getId).limit(8).toList();
        String answer;
        if (!matched.isEmpty()) {
            String summaryList = matched.stream().limit(5)
                    .map(t -> "#" + t.getId() + " \"" + t.getTitle() + "\" (" + t.getStatus() + ", " + t.getPriority() + ")")
                    .collect(Collectors.joining("; "));
            answer = "Found " + matched.size() + " matching task(s) in \"" + project.getName() + "\": " + summaryList + ".";
        } else {
            long doneCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.DONE).count();
            answer = "Project \"" + project.getName() + "\" (" + project.getStatus() + ") has " + tasks.size()
                    + " task(s) (" + doneCount + " DONE), " + meetings.size() + " meeting(s), and "
                    + documents.size() + " document(s). No specific task titles matched \"" + question + "\".";
        }

        return new AiAnswerResponse(
                PROVIDER_LOCAL,
                answer,
                refIds,
                List.of("Open the referenced tasks or run Project Insights for a full risk breakdown.")
        );
    }

    private String buildLocalMeetingSummary(Meeting meeting, List<MeetingAttendee> attendees) {
        long accepted = attendees.stream().filter(a -> a.getStatus().name().equals("ACCEPTED")).count();
        StringBuilder sb = new StringBuilder();
        sb.append("Meeting \"").append(meeting.getTitle()).append("\" (").append(meeting.getStatus()).append(") with ")
                .append(attendees.size()).append(" participant(s) (").append(accepted).append(" accepted).");
        if (meeting.getNotes() != null && !meeting.getNotes().isBlank()) {
            sb.append(" Notes: ").append(truncate(meeting.getNotes().trim(), 240));
        }
        if (meeting.getOutcomes() != null && !meeting.getOutcomes().isBlank()) {
            sb.append(" Outcomes: ").append(truncate(meeting.getOutcomes().trim(), 200));
        }
        return sb.toString();
    }

    private List<String> extractLocalDecisions(Meeting meeting) {
        List<String> decisions = new ArrayList<>();
        if (meeting.getOutcomes() != null && !meeting.getOutcomes().isBlank()) {
            for (String line : meeting.getOutcomes().split("\\r?\\n")) {
                String trimmed = line.replaceFirst("^[-*\\d.)\\s]+", "").trim();
                if (!trimmed.isEmpty()) decisions.add(trimmed);
            }
        }
        if (decisions.isEmpty() && meeting.getAgenda() != null && !meeting.getAgenda().isBlank()) {
            decisions.add("Reviewed agenda topics: " + truncate(meeting.getAgenda().replaceAll("\\r?\\n", "; "), 160));
        }
        if (decisions.isEmpty()) {
            decisions.add("No explicit decisions recorded yet — update meeting outcomes to capture key decisions.");
        }
        return decisions;
    }

    private List<ExtractedActionItem> extractLocalActionItems(Meeting meeting, List<WorkspaceMember> members) {
        List<ExtractedActionItem> items = new ArrayList<>();
        String combined = safeText(meeting.getNotes(), "") + "\n" + safeText(meeting.getOutcomes(), "");
        List<String> actionHints = List.of("todo", "action", "follow up", "follow-up", "need to", "will ", "assign", "fix", "create", "build", "review", "update", "publish");

        for (String rawLine : combined.split("\\r?\\n")) {
            String line = rawLine.replaceFirst("^[-*\\d.)\\s]+", "").trim();
            if (line.length() < 5) continue;
            String lower = line.toLowerCase(Locale.ROOT);
            if (actionHints.stream().anyMatch(lower::contains)) {
                AppUser matchedAssignee = matchMemberInText(lower, members);
                items.add(new ExtractedActionItem(
                        truncate(line, 200),
                        matchedAssignee != null ? matchedAssignee.getId() : null,
                        matchedAssignee != null ? matchedAssignee.getName() : null,
                        LocalDate.now().plusDays(5),
                        "Extracted from meeting notes/outcomes"
                ));
            }
        }

        if (items.isEmpty()) {
            items.add(new ExtractedActionItem(
                    "Share summary & follow-ups from \"" + meeting.getTitle() + "\"",
                    meeting.getOrganizer().getId(),
                    meeting.getOrganizer().getName(),
                    LocalDate.now().plusDays(2),
                    "Default follow-up assigned to meeting organizer"
            ));
        }
        return items;
    }

    private List<ExtractedActionItem> mapDraftActionItems(
            List<ActionItemDraft> drafts, List<WorkspaceMember> members) {
        if (drafts == null) return List.of();
        List<ExtractedActionItem> items = new ArrayList<>();
        for (ActionItemDraft d : drafts) {
            if (d.title() == null || d.title().isBlank()) continue;
            AppUser matched = d.assigneeName() != null
                    ? matchMemberInText(d.assigneeName().toLowerCase(Locale.ROOT), members)
                    : null;
            int days = d.daysUntilDue() != null && d.daysUntilDue() >= 1 ? Math.min(d.daysUntilDue(), 60) : 5;
            items.add(new ExtractedActionItem(
                    truncate(d.title().trim(), 200),
                    matched != null ? matched.getId() : null,
                    matched != null ? matched.getName() : null,
                    LocalDate.now().plusDays(days),
                    safeText(d.rationale(), "Extracted by TeamPilot AI")
            ));
        }
        return items;
    }

    private AppUser matchMemberInText(String lowerText, List<WorkspaceMember> members) {
        for (WorkspaceMember m : members) {
            String fullName = m.getUser().getName().toLowerCase(Locale.ROOT);
            String firstName = fullName.split("\\s+")[0];
            if (lowerText.contains(fullName) || (firstName.length() >= 3 && lowerText.contains(firstName))) {
                return m.getUser();
            }
        }
        return null;
    }

    private TaskPriority inferPriority(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("urgent") || lower.contains("asap") || lower.contains("outage") || lower.contains("blocker") || lower.contains("critical")) {
            return TaskPriority.URGENT;
        }
        if (lower.contains("security") || lower.contains("bug") || lower.contains("crash") || lower.contains("important") || lower.contains("high")) {
            return TaskPriority.HIGH;
        }
        if (lower.contains("minor") || lower.contains("typo") || lower.contains("cleanup") || lower.contains("low")) {
            return TaskPriority.LOW;
        }
        return TaskPriority.MEDIUM;
    }

    private TaskPriority parsePriority(String raw, TaskPriority fallback) {
        if (raw == null) return fallback;
        try {
            return TaskPriority.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private List<String> buildLocalSubtaskSteps(String topic) {
        String shortTopic = truncate(topic.trim(), 70);
        return List.of(
                "Define requirements & edge cases for: " + shortTopic,
                "Implement core logic & API/data changes for: " + shortTopic,
                "Add unit & integration tests for: " + shortTopic,
                "Review, verify, and update documentation"
        );
    }

    private String safeText(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    private List<String> nonEmptyList(List<String> primary, List<String> fallback) {
        return (primary != null && !primary.isEmpty()) ? primary : fallback;
    }

    private String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }

    private String capitalizeFirst(String text) {
        if (text == null || text.isEmpty()) return text;
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private record ProjectDraft(String executiveSummary, List<String> risks, List<String> recommendedActions) {}

    private record QuestionDraft(String answer, List<Long> referencedTaskIds, List<String> suggestedNextSteps) {}

    private record ActionItemDraft(String title, String assigneeName, Integer daysUntilDue, String rationale) {}

    private record MeetingDraft(String summary, List<String> keyDecisions, List<ActionItemDraft> actionItems) {}

    private record TaskSuggestDraft(
            String suggestedTitle,
            String suggestedDescription,
            String recommendedPriority,
            Integer daysUntilDue,
            List<String> suggestedSubtasks,
            String reasoning) {}

    private record BreakdownDraft(List<String> suggestedSubtasks, String reasoning) {}
}
