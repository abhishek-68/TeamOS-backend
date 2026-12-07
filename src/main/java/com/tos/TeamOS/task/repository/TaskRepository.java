package com.tos.TeamOS.task.repository;

import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByProject_Id(Long projectId);

    List<Task> findByProject_Workspace_Id(Long workspaceId);

    List<Task> findByParentTask_IdOrderByCreatedAtAsc(Long parentTaskId);

    List<Task> findByParentTask_IdIn(List<Long> parentTaskIds);

    List<Task> findByProject_Workspace_IdAndAssignee_IdOrderByCreatedAtDesc(Long workspaceId, Long assigneeId);

    long countByParentTask_Id(Long parentTaskId);

    @Query("""
            SELECT t FROM Task t
            WHERE t.project.id = :projectId
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:assigneeId IS NULL OR t.assignee.id = :assigneeId)
              AND (:search IS NULL OR LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(t.description, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY t.createdAt DESC
            """)
    List<Task> findByProjectWithFilters(
            @Param("projectId") Long projectId,
            @Param("status") TaskStatus status,
            @Param("priority") TaskPriority priority,
            @Param("assigneeId") Long assigneeId,
            @Param("search") String search
    );

    @Modifying
    @Query("UPDATE Task t SET t.parentTask = null WHERE t.project.id = :projectId")
    void clearParentTaskByProjectId(@Param("projectId") Long projectId);

    @Modifying
    @Query("DELETE FROM Task t WHERE t.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);

    @Modifying
    @Query("""
            UPDATE Task t SET t.parentTask = null
            WHERE t.project.id IN (SELECT p.id FROM Project p WHERE p.workspace.id = :workspaceId)
            """)
    void clearParentTaskByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Modifying
    @Query("""
            DELETE FROM Task t
            WHERE t.project.id IN (SELECT p.id FROM Project p WHERE p.workspace.id = :workspaceId)
            """)
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
