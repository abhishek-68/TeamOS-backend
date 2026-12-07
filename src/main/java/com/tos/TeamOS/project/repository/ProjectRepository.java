package com.tos.TeamOS.project.repository;

import com.tos.TeamOS.project.model.Project;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository
        extends JpaRepository<Project, Long> {

    List<Project> findByWorkspace_Id(Long workspaceId);

    Optional<Project> findByIdAndWorkspace_Id(
            Long projectId,
            Long workspaceId
    );

    void deleteByWorkspace_Id(Long workspaceId);

}