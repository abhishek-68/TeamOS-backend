package com.tos.TeamOS.document.repository;

import com.tos.TeamOS.document.model.DocumentVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DocumentVersionRepository extends JpaRepository<DocumentVersion, Long> {

    List<DocumentVersion> findByDocument_IdOrderByVersionNumberDesc(Long documentId);

    Optional<DocumentVersion> findByDocument_IdAndVersionNumber(Long documentId, int versionNumber);

    @Modifying
    @Query("DELETE FROM DocumentVersion v WHERE v.document.id = :documentId")
    void deleteByDocumentId(@Param("documentId") Long documentId);

    @Modifying
    @Query("""
            DELETE FROM DocumentVersion v
            WHERE v.document.id IN (SELECT d.id FROM Document d WHERE d.workspace.id = :workspaceId)
            """)
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
