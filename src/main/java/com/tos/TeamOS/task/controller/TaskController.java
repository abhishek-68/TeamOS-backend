package com.tos.TeamOS.task.controller;

import com.tos.TeamOS.task.dto.AssignTaskRequest;
import com.tos.TeamOS.task.dto.CreateTaskCommentRequest;
import com.tos.TeamOS.task.dto.CreateTaskRequest;
import com.tos.TeamOS.task.dto.TaskCommentResponse;
import com.tos.TeamOS.task.dto.TaskResponse;
import com.tos.TeamOS.task.dto.UpdateTaskRequest;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping("/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse createTask(
            @PathVariable Long projectId,
            @Valid @RequestBody CreateTaskRequest request,
            Authentication authentication) {

        return taskService.createTask(projectId, request, authentication.getName());
    }

    @GetMapping("/projects/{projectId}/tasks")
    public List<TaskResponse> getProjectTasks(
            @PathVariable Long projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String search,
            Authentication authentication) {

        return taskService.getProjectTasks(
                projectId, status, priority, assigneeId, search, authentication.getName()
        );
    }

    @GetMapping("/tasks/{taskId}")
    public TaskResponse getTaskById(
            @PathVariable Long taskId,
            Authentication authentication) {

        return taskService.getTaskById(taskId, authentication.getName());
    }

    @PatchMapping("/tasks/{taskId}")
    public TaskResponse updateTask(
            @PathVariable Long taskId,
            @Valid @RequestBody UpdateTaskRequest request,
            Authentication authentication) {

        return taskService.updateTask(taskId, request, authentication.getName());
    }

    @PatchMapping("/tasks/{taskId}/assign")
    public TaskResponse assignTask(
            @PathVariable Long taskId,
            @Valid @RequestBody AssignTaskRequest request,
            Authentication authentication) {

        return taskService.assignTask(taskId, request, authentication.getName());
    }

    @DeleteMapping("/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(
            @PathVariable Long taskId,
            Authentication authentication) {

        taskService.deleteTask(taskId, authentication.getName());
    }

    @PostMapping("/tasks/{taskId}/subtasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse createSubtask(
            @PathVariable Long taskId,
            @Valid @RequestBody CreateTaskRequest request,
            Authentication authentication) {

        return taskService.createSubtask(taskId, request, authentication.getName());
    }

    @GetMapping("/tasks/{taskId}/subtasks")
    public List<TaskResponse> getSubtasks(
            @PathVariable Long taskId,
            Authentication authentication) {

        return taskService.getSubtasks(taskId, authentication.getName());
    }

    @GetMapping("/workspaces/{workspaceId}/tasks/my")
    public List<TaskResponse> getMyTasksInWorkspace(
            @PathVariable Long workspaceId,
            Authentication authentication) {

        return taskService.getMyTasksInWorkspace(workspaceId, authentication.getName());
    }

    @PostMapping("/tasks/{taskId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskCommentResponse addComment(
            @PathVariable Long taskId,
            @Valid @RequestBody CreateTaskCommentRequest request,
            Authentication authentication) {

        return taskService.addComment(taskId, request, authentication.getName());
    }

    @GetMapping("/tasks/{taskId}/comments")
    public List<TaskCommentResponse> getComments(
            @PathVariable Long taskId,
            Authentication authentication) {

        return taskService.getComments(taskId, authentication.getName());
    }

    @DeleteMapping("/tasks/{taskId}/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(
            @PathVariable Long taskId,
            @PathVariable Long commentId,
            Authentication authentication) {

        taskService.deleteComment(taskId, commentId, authentication.getName());
    }
}
