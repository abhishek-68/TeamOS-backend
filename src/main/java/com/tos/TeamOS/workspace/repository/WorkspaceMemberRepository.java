package com.tos.TeamOS.workspace.repository;

import com.tos.TeamOS.workspace.model.WorkspaceMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WorkspaceMemberRepository
        extends JpaRepository<WorkspaceMember, Long> {

    List<WorkspaceMember> findByUser_Id(Long userId);

    List<WorkspaceMember> findByWorkspace_Id(Long workspaceId);

    Optional<WorkspaceMember> findByWorkspace_IdAndUser_Id(
            Long workspaceId,
            Long userId
    );

    boolean existsByWorkspace_IdAndUser_Id(
            Long workspaceId,
            Long userId
    );

    void deleteByWorkspace_Id(Long workspaceId);
}
