package com.tos.TeamOS.ai.dto;

import java.util.List;

public record MeetingSummaryResponse(
        String provider,
        Long meetingId,
        String meetingTitle,
        String summary,
        List<String> keyDecisions,
        List<ExtractedActionItem> extractedActionItems,
        int createdActionItemsCount
) {}
