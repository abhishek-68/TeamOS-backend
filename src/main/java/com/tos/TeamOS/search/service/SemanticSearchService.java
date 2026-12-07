package com.tos.TeamOS.search.service;

import com.tos.TeamOS.search.dto.*;
import com.tos.TeamOS.search.model.KnowledgeSourceType;

import java.util.List;

public interface SemanticSearchService {

    void indexEntity(
            Long workspaceId,
            Long projectId,
            KnowledgeSourceType sourceType,
            Long sourceId,
            String title,
            String content
    );

    void removeEntity(KnowledgeSourceType sourceType, Long sourceId);

    void removeWorkspaceVectors(Long workspaceId);

    void removeProjectVectors(Long projectId);

    ReindexResponse reindexWorkspace(Long workspaceId, String authenticatedEmail);

    List<SemanticSearchResult> search(Long workspaceId, SemanticSearchRequest request, String authenticatedEmail);

    RagAnswerResponse ragAsk(Long workspaceId, RagQuestionRequest request, String authenticatedEmail);
}
