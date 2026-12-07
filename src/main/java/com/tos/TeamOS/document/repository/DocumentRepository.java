package com.tos.TeamOS.document.repository;

import com.tos.TeamOS.document.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    @Query("""
            SELECT d FROM Document d
            WHERE d.workspace.id = :workspaceId
              AND (:projectId IS NULL OR d.project.id = :projectId)
              AND (:search IS NULL
                   OR LOWER(d.title) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(d.content) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(d.tags, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY d.updatedAt DESC
            """)
    List<Document> searchWorkspaceDocuments(
            @Param("workspaceId") Long workspaceId,
            @Param("projectId") Long projectId,
            @Param("search") String search
    );

    @Modifying
    @Query("UPDATE Document d SET d.project = null WHERE d.project.id = :projectId")
    void clearProjectByProjectId(@Param("projectId") Long projectId);

    @Modifying
    @Query("DELETE FROM Document d WHERE d.workspace.id = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
