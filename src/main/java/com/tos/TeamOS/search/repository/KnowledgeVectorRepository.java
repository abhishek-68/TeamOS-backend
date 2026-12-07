package com.tos.TeamOS.search.repository;

import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.search.model.KnowledgeVector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface KnowledgeVectorRepository extends JpaRepository<KnowledgeVector, Long> {

    Optional<KnowledgeVector> findBySourceTypeAndSourceId(KnowledgeSourceType sourceType, Long sourceId);

    List<KnowledgeVector> findByWorkspaceId(Long workspaceId);

    List<KnowledgeVector> findByWorkspaceIdAndProjectId(Long workspaceId, Long projectId);

    List<KnowledgeVector> findByWorkspaceIdAndSourceTypeIn(Long workspaceId, Collection<KnowledgeSourceType> sourceTypes);

    @Modifying
    @Query("DELETE FROM KnowledgeVector kv WHERE kv.sourceType = :sourceType AND kv.sourceId = :sourceId")
    void deleteBySourceTypeAndSourceId(
            @Param("sourceType") KnowledgeSourceType sourceType,
            @Param("sourceId") Long sourceId
    );

    @Modifying
    @Query("DELETE FROM KnowledgeVector kv WHERE kv.workspaceId = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Modifying
    @Query("DELETE FROM KnowledgeVector kv WHERE kv.projectId = :projectId AND kv.sourceType IN :types")
    void deleteByProjectIdAndSourceTypeIn(
            @Param("projectId") Long projectId,
            @Param("types") Collection<KnowledgeSourceType> types
    );
}
