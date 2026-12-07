package com.tos.TeamOS.task.service;

import com.tos.TeamOS.task.dto.AssignTaskRequest;
import com.tos.TeamOS.task.dto.CreateTaskCommentRequest;
import com.tos.TeamOS.task.dto.CreateTaskRequest;
import com.tos.TeamOS.task.dto.TaskCommentResponse;
import com.tos.TeamOS.task.dto.TaskResponse;
import com.tos.TeamOS.task.dto.UpdateTaskRequest;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;

import java.util.List;

public interface TaskService {

    TaskResponse createTask(
            Long projectId,
            CreateTaskRequest request,
            String authenticatedEmail
    );

    List<TaskResponse> getProjectTasks(
            Long projectId,
            TaskStatus status,
            TaskPriority priority,
            Long assigneeId,
            String search,
            String authenticatedEmail
    );

    TaskResponse getTaskById(
            Long taskId,
            String authenticatedEmail
    );

    TaskResponse updateTask(
            Long taskId,
            UpdateTaskRequest request,
            String authenticatedEmail
    );

    TaskResponse assignTask(
            Long taskId,
            AssignTaskRequest request,
            String authenticatedEmail
    );

    void deleteTask(
            Long taskId,
            String authenticatedEmail
    );

    TaskResponse createSubtask(
            Long parentTaskId,
            CreateTaskRequest request,
            String authenticatedEmail
    );

    List<TaskResponse> getSubtasks(
            Long parentTaskId,
            String authenticatedEmail
    );

    List<TaskResponse> getMyTasksInWorkspace(
            Long workspaceId,
            String authenticatedEmail
    );

    TaskCommentResponse addComment(
            Long taskId,
            CreateTaskCommentRequest request,
            String authenticatedEmail
    );

    List<TaskCommentResponse> getComments(
            Long taskId,
            String authenticatedEmail
    );

    void deleteComment(
            Long taskId,
            Long commentId,
            String authenticatedEmail
    );
}
