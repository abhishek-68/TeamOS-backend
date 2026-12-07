package com.tos.TeamOS.collaboration.repository;

import com.tos.TeamOS.collaboration.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByRecipient_IdOrderByCreatedAtDesc(Long recipientId);

    List<Notification> findTop50ByRecipient_IdAndIsReadFalseOrderByCreatedAtDesc(Long recipientId);

    long countByRecipient_IdAndIsReadFalse(Long recipientId);

    Optional<Notification> findByIdAndRecipient_Id(Long id, Long recipientId);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.isRead = true, n.readAt = :readAt
            WHERE n.recipient.id = :recipientId AND n.isRead = false
            """)
    int markAllAsReadByRecipientId(@Param("recipientId") Long recipientId, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.workspaceId = :workspaceId")
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
