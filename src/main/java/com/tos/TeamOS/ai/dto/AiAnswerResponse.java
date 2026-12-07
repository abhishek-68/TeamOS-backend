package com.tos.TeamOS.ai.dto;

import java.util.List;

public record AiAnswerResponse(
        String provider,
        String answer,
        List<Long> referencedTaskIds,
        List<String> suggestedNextSteps
) {}
