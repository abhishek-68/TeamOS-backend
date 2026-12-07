package com.tos.TeamOS.meeting.service;

import com.tos.TeamOS.meeting.dto.*;

import java.util.List;

public interface MeetingService {

    MeetingResponse createMeeting(Long workspaceId, CreateMeetingRequest request, String authenticatedEmail);

    List<MeetingResponse> getWorkspaceMeetings(Long workspaceId, Long projectId, String authenticatedEmail);

    MeetingResponse getMeetingById(Long meetingId, String authenticatedEmail);

    MeetingResponse updateMeeting(Long meetingId, UpdateMeetingRequest request, String authenticatedEmail);

    void deleteMeeting(Long meetingId, String authenticatedEmail);

    MeetingResponse inviteAttendees(Long meetingId, InviteAttendeesRequest request, String authenticatedEmail);

    MeetingAttendeeResponse updateRsvp(Long meetingId, UpdateRsvpRequest request, String authenticatedEmail);

    void removeAttendee(Long meetingId, Long userId, String authenticatedEmail);

    MeetingActionItemResponse addActionItem(Long meetingId, CreateActionItemRequest request, String authenticatedEmail);

    MeetingActionItemResponse updateActionItem(
            Long meetingId, Long itemId, UpdateActionItemRequest request, String authenticatedEmail);

    void deleteActionItem(Long meetingId, Long itemId, String authenticatedEmail);
}
