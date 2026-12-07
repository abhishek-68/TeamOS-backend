package com.tos.TeamOS.collaboration.repository;

import com.tos.TeamOS.collaboration.model.ActivityEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, Long> {

    List<ActivityEvent> findTop50ByWorkspace_IdOrderByCreatedAtDesc(Long workspaceId);

    List<ActivityEvent> findTop50ByProjectIdOrderByCreatedAtDesc(Long projectId);

    @Modifying
    @Query("DELETE FROM ActivityEvent a WHERE a.workspace.id = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
