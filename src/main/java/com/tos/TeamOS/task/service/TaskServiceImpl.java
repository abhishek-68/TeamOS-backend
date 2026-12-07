package com.tos.TeamOS.task.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.task.dto.AssignTaskRequest;
import com.tos.TeamOS.task.dto.CreateTaskCommentRequest;
import com.tos.TeamOS.task.dto.CreateTaskRequest;
import com.tos.TeamOS.task.dto.TaskCommentResponse;
import com.tos.TeamOS.task.dto.TaskResponse;
import com.tos.TeamOS.task.dto.UpdateTaskRequest;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskComment;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

@Service
public class TaskServiceImpl implements TaskService {

    private final TaskRepository taskRepository;
    private final TaskCommentRepository commentRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TaskServiceImpl(
            TaskRepository taskRepository,
            TaskCommentRepository commentRepository,
            ProjectRepository projectRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.taskRepository = taskRepository;
        this.commentRepository = commentRepository;
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TaskResponse createTask(
            Long projectId,
            CreateTaskRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = findProjectOrThrow(projectId);
        WorkspaceMember membership = getMembership(project.getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        Task parentTask = resolveParentTask(projectId, request.parentTaskId());
        return createTaskInternal(project, user, request, parentTask);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> getProjectTasks(
            Long projectId,
            TaskStatus status,
            TaskPriority priority,
            Long assigneeId,
            String search,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = findProjectOrThrow(projectId);
        getMembership(project.getWorkspace().getId(), user.getId());

        String normalizedSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        return taskRepository.findByProjectWithFilters(projectId, status, priority, assigneeId, normalizedSearch)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TaskResponse getTaskById(Long taskId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = getAuthorizedTask(taskId, user.getId());
        return toResponse(task);
    }

    @Override
    @Transactional
    public TaskResponse updateTask(
            Long taskId,
            UpdateTaskRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = findTaskOrThrow(taskId);
        WorkspaceMember membership = getMembership(task.getProject().getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        if (request.title() == null
                && request.description() == null
                && request.status() == null
                && request.priority() == null
                && request.dueDate() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Provide at least one field to update"
            );
        }

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Task title cannot be blank"
                );
            }
            task.setTitle(request.title().trim());
        }

        if (request.description() != null) {
            task.setDescription(request.description());
        }

        if (request.status() != null) {
            task.setStatus(request.status());
        }

        if (request.priority() != null) {
            task.setPriority(request.priority());
        }

        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }

        Long workspaceId = task.getProject().getWorkspace().getId();
        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                task.getProject().getId(),
                task.getId(),
                user.getId(),
                ActivityType.TASK_UPDATED,
                user.getName() + " updated task \"" + task.getTitle() + "\" (" + task.getStatus() + ")"
        ));
        if (task.getAssignee() != null) {
            eventPublisher.publishEvent(new TeamNotificationEvent(
                    task.getAssignee().getId(),
                    user.getId(),
                    workspaceId,
                    task.getProject().getId(),
                    task.getId(),
                    NotificationType.TASK_UPDATED,
                    "Task updated: " + task.getTitle(),
                    user.getName() + " updated \"" + task.getTitle() + "\" (status: " + task.getStatus() + ")."
            ));
        }
        eventPublisher.publishEvent(buildTaskVectorEvent(task));

        return toResponse(task);
    }

    @Override
    @Transactional
    public TaskResponse assignTask(
            Long taskId,
            AssignTaskRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = findTaskOrThrow(taskId);
        Long workspaceId = task.getProject().getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        AppUser assignee = resolveAssignee(workspaceId, request.assigneeId());
        task.setAssignee(assignee);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                task.getProject().getId(),
                task.getId(),
                user.getId(),
                ActivityType.TASK_ASSIGNED,
                assignee != null
                        ? user.getName() + " assigned \"" + task.getTitle() + "\" to " + assignee.getName()
                        : user.getName() + " unassigned \"" + task.getTitle() + "\""
        ));
        if (assignee != null) {
            eventPublisher.publishEvent(new TeamNotificationEvent(
                    assignee.getId(),
                    user.getId(),
                    workspaceId,
                    task.getProject().getId(),
                    task.getId(),
                    NotificationType.TASK_ASSIGNED,
                    "Task assigned to you",
                    user.getName() + " assigned you to \"" + task.getTitle() + "\"."
            ));
        }
        eventPublisher.publishEvent(buildTaskVectorEvent(task));

        return toResponse(task);
    }

    @Override
    @Transactional
    public void deleteTask(Long taskId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = findTaskOrThrow(taskId);
        WorkspaceMember membership = getMembership(task.getProject().getWorkspace().getId(), user.getId());

        boolean isAdminOrOwner = membership.getRole() == WorkspaceRole.OWNER
                || membership.getRole() == WorkspaceRole.ADMIN;
        boolean isCreator = task.getCreatedBy().getId().equals(user.getId());

        if (!isAdminOrOwner && !isCreator) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only workspace admins, owners, or the task creator can delete this task"
            );
        }

        Long workspaceId = task.getProject().getWorkspace().getId();
        Long projectId = task.getProject().getId();
        String taskTitle = task.getTitle();

        List<Task> tasksBottomUp = collectHierarchyBottomUp(task);
        List<Long> taskIds = tasksBottomUp.stream().map(Task::getId).toList();
        commentRepository.deleteByTask_IdIn(taskIds);
        for (Task current : tasksBottomUp) {
            taskRepository.delete(current);
        }

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                projectId,
                taskId,
                user.getId(),
                ActivityType.TASK_DELETED,
                user.getName() + " deleted task \"" + taskTitle + "\""
        ));
        for (Long deletedTaskId : taskIds) {
            eventPublisher.publishEvent(KnowledgeIndexEvent.remove(KnowledgeSourceType.TASK, deletedTaskId));
        }
    }

    @Override
    @Transactional
    public TaskResponse createSubtask(
            Long parentTaskId,
            CreateTaskRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task parentTask = findTaskOrThrow(parentTaskId);
        WorkspaceMember membership = getMembership(parentTask.getProject().getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        if (request.parentTaskId() != null && !request.parentTaskId().equals(parentTaskId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Subtask parentTaskId in body must match path taskId"
            );
        }

        return createTaskInternal(parentTask.getProject(), user, request, parentTask);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> getSubtasks(Long parentTaskId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        getAuthorizedTask(parentTaskId, user.getId());

        return taskRepository.findByParentTask_IdOrderByCreatedAtAsc(parentTaskId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> getMyTasksInWorkspace(Long workspaceId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        getMembership(workspaceId, user.getId());

        return taskRepository.findByProject_Workspace_IdAndAssignee_IdOrderByCreatedAtDesc(workspaceId, user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public TaskCommentResponse addComment(
            Long taskId,
            CreateTaskCommentRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = findTaskOrThrow(taskId);
        WorkspaceMember membership = getMembership(task.getProject().getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        TaskComment comment = new TaskComment();
        comment.setTask(task);
        comment.setAuthor(user);
        comment.setContent(request.content().trim());

        TaskComment savedComment = commentRepository.save(comment);
        Long workspaceId = task.getProject().getWorkspace().getId();
        Long projectId = task.getProject().getId();

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                projectId,
                taskId,
                user.getId(),
                ActivityType.COMMENT_ADDED,
                user.getName() + " commented on \"" + task.getTitle() + "\""
        ));

        Set<Long> notifiedRecipientIds = new HashSet<>();
        if (task.getAssignee() != null && notifiedRecipientIds.add(task.getAssignee().getId())) {
            eventPublisher.publishEvent(new TeamNotificationEvent(
                    task.getAssignee().getId(),
                    user.getId(),
                    workspaceId,
                    projectId,
                    taskId,
                    NotificationType.TASK_COMMENTED,
                    "New comment on " + task.getTitle(),
                    user.getName() + " commented on a task assigned to you."
            ));
        }
        if (task.getCreatedBy() != null && notifiedRecipientIds.add(task.getCreatedBy().getId())) {
            eventPublisher.publishEvent(new TeamNotificationEvent(
                    task.getCreatedBy().getId(),
                    user.getId(),
                    workspaceId,
                    projectId,
                    taskId,
                    NotificationType.TASK_COMMENTED,
                    "New comment on " + task.getTitle(),
                    user.getName() + " commented on a task you created."
            ));
        }
        eventPublisher.publishEvent(KnowledgeIndexEvent.upsert(
                workspaceId,
                projectId,
                KnowledgeSourceType.TASK_COMMENT,
                savedComment.getId(),
                "Comment on " + task.getTitle(),
                user.getName() + " commented on " + task.getTitle() + ": " + savedComment.getContent()
        ));

        return toCommentResponse(savedComment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskCommentResponse> getComments(Long taskId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        getAuthorizedTask(taskId, user.getId());

        return commentRepository.findByTask_IdOrderByCreatedAtAsc(taskId)
                .stream()
                .map(this::toCommentResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteComment(Long taskId, Long commentId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Task task = findTaskOrThrow(taskId);
        WorkspaceMember membership = getMembership(task.getProject().getWorkspace().getId(), user.getId());

        TaskComment comment = commentRepository.findByIdAndTask_Id(commentId, taskId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Comment not found"
                ));

        boolean isAdminOrOwner = membership.getRole() == WorkspaceRole.OWNER
                || membership.getRole() == WorkspaceRole.ADMIN;
        boolean isAuthor = comment.getAuthor().getId().equals(user.getId());

        if (!isAdminOrOwner && !isAuthor) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only workspace admins, owners, or the comment author can delete this comment"
            );
        }

        commentRepository.delete(comment);
        eventPublisher.publishEvent(KnowledgeIndexEvent.remove(KnowledgeSourceType.TASK_COMMENT, commentId));
    }

    private TaskResponse createTaskInternal(
            Project project,
            AppUser user,
            CreateTaskRequest request,
            Task parentTask) {

        AppUser assignee = resolveAssignee(project.getWorkspace().getId(), request.assigneeId());

        Task task = new Task();
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setProject(project);
        task.setCreatedBy(user);
        task.setAssignee(assignee);
        task.setParentTask(parentTask);
        task.setStatus(TaskStatus.TODO);
        task.setPriority(request.priority() != null ? request.priority() : TaskPriority.MEDIUM);
        task.setDueDate(request.dueDate());

        Task savedTask = taskRepository.save(task);
        Long workspaceId = project.getWorkspace().getId();

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                project.getId(),
                savedTask.getId(),
                user.getId(),
                parentTask != null ? ActivityType.SUBTASK_CREATED : ActivityType.TASK_CREATED,
                user.getName()
                        + (parentTask != null ? " created subtask \"" : " created task \"")
                        + savedTask.getTitle() + "\""
        ));
        if (assignee != null) {
            eventPublisher.publishEvent(new TeamNotificationEvent(
                    assignee.getId(),
                    user.getId(),
                    workspaceId,
                    project.getId(),
                    savedTask.getId(),
                    NotificationType.TASK_ASSIGNED,
                    "Task assigned to you",
                    user.getName() + " assigned you to \"" + savedTask.getTitle() + "\"."
            ));
        }
        eventPublisher.publishEvent(buildTaskVectorEvent(savedTask));

        return toResponse(savedTask);
    }

    private KnowledgeIndexEvent buildTaskVectorEvent(Task task) {
        String assigneeName = task.getAssignee() != null ? task.getAssignee().getName() : "Unassigned";
        String description = task.getDescription() != null ? task.getDescription() : "";
        String content = "Task [" + task.getStatus() + "/" + task.getPriority() + "] " + task.getTitle()
                + " Assignee: " + assigneeName + " Due: " + task.getDueDate() + " " + description;
        return KnowledgeIndexEvent.upsert(
                task.getProject().getWorkspace().getId(),
                task.getProject().getId(),
                KnowledgeSourceType.TASK,
                task.getId(),
                task.getTitle(),
                content
        );
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"
                ));
    }

    private WorkspaceMember getMembership(Long workspaceId, Long userId) {
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Workspace not found"
                ));
    }

    private void requireWritePermission(WorkspaceMember member) {
        if (member.getRole() == WorkspaceRole.VIEWER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Viewers cannot modify tasks"
            );
        }
    }

    private Project findProjectOrThrow(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"
                ));
    }

    private Task findTaskOrThrow(Long taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Task not found"
                ));
    }

    private Task getAuthorizedTask(Long taskId, Long userId) {
        Task task = findTaskOrThrow(taskId);
        getMembership(task.getProject().getWorkspace().getId(), userId);
        return task;
    }

    private AppUser resolveAssignee(Long workspaceId, Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, assigneeId)
                .map(WorkspaceMember::getUser)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Assignee must be a member of the workspace"
                ));
    }

    private Task resolveParentTask(Long projectId, Long parentTaskId) {
        if (parentTaskId == null) {
            return null;
        }
        Task parentTask = taskRepository.findById(parentTaskId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Parent task not found"
                ));
        if (!parentTask.getProject().getId().equals(projectId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Parent task must belong to the same project"
            );
        }
        return parentTask;
    }

    private List<Task> collectHierarchyBottomUp(Task root) {
        List<Task> collected = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        Queue<Long> frontier = new ArrayDeque<>();

        collected.add(root);
        visited.add(root.getId());
        frontier.add(root.getId());

        while (!frontier.isEmpty()) {
            List<Long> batchIds = new ArrayList<>();
            while (!frontier.isEmpty()) {
                batchIds.add(frontier.poll());
            }
            List<Task> children = taskRepository.findByParentTask_IdIn(batchIds);
            for (Task child : children) {
                if (visited.add(child.getId())) {
                    collected.add(child);
                    frontier.add(child.getId());
                }
            }
        }

        Collections.reverse(collected);
        return collected;
    }

    private TaskResponse toResponse(Task task) {
        long subtaskCount = task.getId() != null ? taskRepository.countByParentTask_Id(task.getId()) : 0L;
        long commentCount = task.getId() != null ? commentRepository.countByTask_Id(task.getId()) : 0L;
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getProject().getId(),
                task.getProject().getWorkspace().getId(),
                task.getCreatedBy().getId(),
                task.getCreatedBy().getName(),
                task.getAssignee() != null ? task.getAssignee().getId() : null,
                task.getAssignee() != null ? task.getAssignee().getName() : null,
                task.getParentTask() != null ? task.getParentTask().getId() : null,
                task.getStatus(),
                task.getPriority(),
                task.getDueDate(),
                subtaskCount,
                commentCount,
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }

    private TaskCommentResponse toCommentResponse(TaskComment comment) {
        return new TaskCommentResponse(
                comment.getId(),
                comment.getTask().getId(),
                comment.getAuthor().getId(),
                comment.getAuthor().getName(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt()
        );
    }
}
