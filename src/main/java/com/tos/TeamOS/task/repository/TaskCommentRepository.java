package com.tos.TeamOS.task.repository;

import com.tos.TeamOS.task.model.TaskComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TaskCommentRepository extends JpaRepository<TaskComment, Long> {

    List<TaskComment> findByTask_IdOrderByCreatedAtAsc(Long taskId);

    List<TaskComment> findByTask_Project_Workspace_Id(Long workspaceId);

    Optional<TaskComment> findByIdAndTask_Id(Long commentId, Long taskId);

    long countByTask_Id(Long taskId);

    void deleteByTask_IdIn(List<Long> taskIds);

    @Modifying
    @Query("DELETE FROM TaskComment c WHERE c.task.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);

    @Modifying
    @Query("""
            DELETE FROM TaskComment c
            WHERE c.task.id IN (
                SELECT t.id FROM Task t WHERE t.project.workspace.id = :workspaceId
            )
            """)
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
