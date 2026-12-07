package com.tos.TeamOS.meeting.repository;

import com.tos.TeamOS.meeting.model.Meeting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MeetingRepository extends JpaRepository<Meeting, Long> {

    List<Meeting> findByWorkspace_IdOrderByScheduledAtDesc(Long workspaceId);

    List<Meeting> findByWorkspace_IdAndProject_IdOrderByScheduledAtDesc(Long workspaceId, Long projectId);

    @Modifying
    @Query("UPDATE Meeting m SET m.project = null WHERE m.project.id = :projectId")
    void clearProjectByProjectId(@Param("projectId") Long projectId);

    @Modifying
    @Query("DELETE FROM Meeting m WHERE m.workspace.id = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
