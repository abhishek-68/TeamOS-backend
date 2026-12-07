package com.tos.TeamOS.search.event;

import com.tos.TeamOS.search.model.KnowledgeSourceType;

public record KnowledgeIndexEvent(
        Long workspaceId,
        Long projectId,
        KnowledgeSourceType sourceType,
        Long sourceId,
        String title,
        String content,
        boolean delete
) {
    public static KnowledgeIndexEvent upsert(
            Long workspaceId,
            Long projectId,
            KnowledgeSourceType sourceType,
            Long sourceId,
            String title,
            String content) {
        return new KnowledgeIndexEvent(workspaceId, projectId, sourceType, sourceId, title, content, false);
    }

    public static KnowledgeIndexEvent remove(KnowledgeSourceType sourceType, Long sourceId) {
        return new KnowledgeIndexEvent(null, null, sourceType, sourceId, null, null, true);
    }

    public static KnowledgeIndexEvent removeWorkspace(Long workspaceId) {
        return new KnowledgeIndexEvent(workspaceId, null, null, null, null, null, true);
    }

    public static KnowledgeIndexEvent removeProject(Long projectId) {
        return new KnowledgeIndexEvent(null, projectId, KnowledgeSourceType.PROJECT, projectId, null, null, true);
    }
}
