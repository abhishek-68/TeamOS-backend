package com.tos.TeamOS.ai.controller;

import com.tos.TeamOS.ai.dto.*;
import com.tos.TeamOS.ai.service.TeamPilotAiService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai")
public class AiAssistantController {

    private final TeamPilotAiService aiService;

    public AiAssistantController(TeamPilotAiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/projects/{projectId}/insights")
    public ProjectInsightsResponse analyzeProject(
            @PathVariable Long projectId,
            Authentication authentication) {
        return aiService.analyzeProject(projectId, authentication.getName());
    }

    @PostMapping("/projects/{projectId}/ask")
    public AiAnswerResponse askProjectQuestion(
            @PathVariable Long projectId,
            @Valid @RequestBody AiQuestionRequest request,
            Authentication authentication) {
        return aiService.askProjectQuestion(projectId, request, authentication.getName());
    }

    @PostMapping("/meetings/{meetingId}/summarize")
    public MeetingSummaryResponse summarizeMeeting(
            @PathVariable Long meetingId,
            @RequestBody(required = false) SummarizeMeetingRequest request,
            Authentication authentication) {
        return aiService.summarizeMeeting(meetingId, request, authentication.getName());
    }

    @PostMapping("/projects/{projectId}/tasks/suggest")
    public TaskSuggestionResponse suggestTask(
            @PathVariable Long projectId,
            @Valid @RequestBody TaskSuggestionRequest request,
            Authentication authentication) {
        return aiService.suggestTask(projectId, request, authentication.getName());
    }

    @PostMapping("/tasks/{taskId}/breakdown")
    public TaskBreakdownResponse breakdownTask(
            @PathVariable Long taskId,
            @RequestBody(required = false) BreakdownTaskRequest request,
            Authentication authentication) {
        return aiService.breakdownTask(taskId, request, authentication.getName());
    }
}
