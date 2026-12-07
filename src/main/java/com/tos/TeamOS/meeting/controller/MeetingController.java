package com.tos.TeamOS.meeting.controller;

import com.tos.TeamOS.meeting.dto.*;
import com.tos.TeamOS.meeting.service.MeetingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping("/workspaces/{workspaceId}/meetings")
    @ResponseStatus(HttpStatus.CREATED)
    public MeetingResponse createMeeting(
            @PathVariable Long workspaceId,
            @Valid @RequestBody CreateMeetingRequest request,
            Authentication authentication) {
        return meetingService.createMeeting(workspaceId, request, authentication.getName());
    }

    @GetMapping("/workspaces/{workspaceId}/meetings")
    public List<MeetingResponse> getWorkspaceMeetings(
            @PathVariable Long workspaceId,
            @RequestParam(required = false) Long projectId,
            Authentication authentication) {
        return meetingService.getWorkspaceMeetings(workspaceId, projectId, authentication.getName());
    }

    @GetMapping("/meetings/{meetingId}")
    public MeetingResponse getMeetingById(
            @PathVariable Long meetingId,
            Authentication authentication) {
        return meetingService.getMeetingById(meetingId, authentication.getName());
    }

    @PatchMapping("/meetings/{meetingId}")
    public MeetingResponse updateMeeting(
            @PathVariable Long meetingId,
            @Valid @RequestBody UpdateMeetingRequest request,
            Authentication authentication) {
        return meetingService.updateMeeting(meetingId, request, authentication.getName());
    }

    @DeleteMapping("/meetings/{meetingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMeeting(
            @PathVariable Long meetingId,
            Authentication authentication) {
        meetingService.deleteMeeting(meetingId, authentication.getName());
    }

    @PostMapping("/meetings/{meetingId}/attendees")
    public MeetingResponse inviteAttendees(
            @PathVariable Long meetingId,
            @Valid @RequestBody InviteAttendeesRequest request,
            Authentication authentication) {
        return meetingService.inviteAttendees(meetingId, request, authentication.getName());
    }

    @PatchMapping("/meetings/{meetingId}/rsvp")
    public MeetingAttendeeResponse updateRsvp(
            @PathVariable Long meetingId,
            @Valid @RequestBody UpdateRsvpRequest request,
            Authentication authentication) {
        return meetingService.updateRsvp(meetingId, request, authentication.getName());
    }

    @DeleteMapping("/meetings/{meetingId}/attendees/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAttendee(
            @PathVariable Long meetingId,
            @PathVariable Long userId,
            Authentication authentication) {
        meetingService.removeAttendee(meetingId, userId, authentication.getName());
    }

    @PostMapping("/meetings/{meetingId}/action-items")
    @ResponseStatus(HttpStatus.CREATED)
    public MeetingActionItemResponse addActionItem(
            @PathVariable Long meetingId,
            @Valid @RequestBody CreateActionItemRequest request,
            Authentication authentication) {
        return meetingService.addActionItem(meetingId, request, authentication.getName());
    }

    @PatchMapping("/meetings/{meetingId}/action-items/{itemId}")
    public MeetingActionItemResponse updateActionItem(
            @PathVariable Long meetingId,
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateActionItemRequest request,
            Authentication authentication) {
        return meetingService.updateActionItem(meetingId, itemId, request, authentication.getName());
    }

    @DeleteMapping("/meetings/{meetingId}/action-items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteActionItem(
            @PathVariable Long meetingId,
            @PathVariable Long itemId,
            Authentication authentication) {
        meetingService.deleteActionItem(meetingId, itemId, authentication.getName());
    }
}
