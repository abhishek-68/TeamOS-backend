package com.tos.TeamOS.collaboration.repository;

import com.tos.TeamOS.collaboration.model.ChatMessage;
import com.tos.TeamOS.collaboration.model.ChatMessageType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop100ByWorkspace_IdAndTypeOrderByCreatedAtDesc(Long workspaceId, ChatMessageType type);

    @Query("""
            SELECT m FROM ChatMessage m
            WHERE m.workspace.id = :workspaceId
              AND m.type = com.tos.TeamOS.collaboration.model.ChatMessageType.DIRECT_MESSAGE
              AND ((m.sender.id = :userAId AND m.recipient.id = :userBId)
                   OR (m.sender.id = :userBId AND m.recipient.id = :userAId))
            ORDER BY m.createdAt ASC
            """)
    List<ChatMessage> findDirectMessagesBetween(
            @Param("workspaceId") Long workspaceId,
            @Param("userAId") Long userAId,
            @Param("userBId") Long userBId
    );

    @Modifying
    @Query("DELETE FROM ChatMessage m WHERE m.workspace.id = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
