package com.tos.TeamOS.meeting.repository;

import com.tos.TeamOS.meeting.model.MeetingActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MeetingActionItemRepository extends JpaRepository<MeetingActionItem, Long> {

    List<MeetingActionItem> findByMeeting_IdOrderByCreatedAtAsc(Long meetingId);

    Optional<MeetingActionItem> findByIdAndMeeting_Id(Long id, Long meetingId);

    @Modifying
    @Query("DELETE FROM MeetingActionItem i WHERE i.meeting.id = :meetingId")
    void deleteByMeetingId(@Param("meetingId") Long meetingId);

    @Modifying
    @Query("""
            DELETE FROM MeetingActionItem i
            WHERE i.meeting.id IN (SELECT m.id FROM Meeting m WHERE m.workspace.id = :workspaceId)
            """)
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
