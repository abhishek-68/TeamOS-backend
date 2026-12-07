package com.tos.TeamOS.search.event;

import com.tos.TeamOS.search.service.SemanticSearchService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class KnowledgeSyncEventListener {

    private final SemanticSearchService semanticSearchService;

    public KnowledgeSyncEventListener(SemanticSearchService semanticSearchService) {
        this.semanticSearchService = semanticSearchService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onKnowledgeIndex(KnowledgeIndexEvent event) {
        if (event.delete()) {
            if (event.sourceType() == com.tos.TeamOS.search.model.KnowledgeSourceType.PROJECT
                    && event.projectId() != null) {
                semanticSearchService.removeProjectVectors(event.projectId());
            } else if (event.sourceType() != null && event.sourceId() != null) {
                semanticSearchService.removeEntity(event.sourceType(), event.sourceId());
            } else if (event.workspaceId() != null) {
                semanticSearchService.removeWorkspaceVectors(event.workspaceId());
            }
            return;
        }

        semanticSearchService.indexEntity(
                event.workspaceId(),
                event.projectId(),
                event.sourceType(),
                event.sourceId(),
                event.title(),
                event.content()
        );
    }
}
