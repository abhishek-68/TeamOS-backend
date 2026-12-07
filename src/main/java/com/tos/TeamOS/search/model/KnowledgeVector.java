package com.tos.TeamOS.search.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "knowledge_vectors",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_knowledge_source",
                columnNames = {"source_type", "source_id"}
        ),
        indexes = {
                @Index(name = "idx_kv_workspace", columnList = "workspace_id"),
                @Index(name = "idx_kv_workspace_project", columnList = "workspace_id, project_id")
        }
)
public class KnowledgeVector {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workspace_id", nullable = false)
    private Long workspaceId;

    @Column(name = "project_id")
    private Long projectId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private KnowledgeSourceType sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(nullable = false, length = 250)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String contentChunk;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String embeddingJson;

    @Column(nullable = false, length = 80)
    private String embeddingModel;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        updatedAt = LocalDateTime.now();
    }
}
