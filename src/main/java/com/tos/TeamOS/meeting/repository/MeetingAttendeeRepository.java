package com.tos.TeamOS.meeting.repository;

import com.tos.TeamOS.meeting.model.MeetingAttendee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MeetingAttendeeRepository extends JpaRepository<MeetingAttendee, Long> {

    List<MeetingAttendee> findByMeeting_IdOrderByAddedAtAsc(Long meetingId);

    Optional<MeetingAttendee> findByMeeting_IdAndUser_Id(Long meetingId, Long userId);

    boolean existsByMeeting_IdAndUser_Id(Long meetingId, Long userId);

    @Modifying
    @Query("DELETE FROM MeetingAttendee a WHERE a.meeting.id = :meetingId")
    void deleteByMeetingId(@Param("meetingId") Long meetingId);

    @Modifying
    @Query("""
            DELETE FROM MeetingAttendee a
            WHERE a.meeting.id IN (SELECT m.id FROM Meeting m WHERE m.workspace.id = :workspaceId)
            """)
    void deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}
