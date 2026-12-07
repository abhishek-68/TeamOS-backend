package com.tos.TeamOS.ai.service;

import com.tos.TeamOS.ai.dto.*;

public interface TeamPilotAiService {

    ProjectInsightsResponse analyzeProject(Long projectId, String authenticatedEmail);

    AiAnswerResponse askProjectQuestion(Long projectId, AiQuestionRequest request, String authenticatedEmail);

    MeetingSummaryResponse summarizeMeeting(
            Long meetingId, SummarizeMeetingRequest request, String authenticatedEmail);

    TaskSuggestionResponse suggestTask(
            Long projectId, TaskSuggestionRequest request, String authenticatedEmail);

    TaskBreakdownResponse breakdownTask(
            Long taskId, BreakdownTaskRequest request, String authenticatedEmail);
}
