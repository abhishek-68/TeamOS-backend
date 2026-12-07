package com.tos.TeamOS.search.dto;

import java.util.List;

public record RagAnswerResponse(
        String provider,
        String embeddingModel,
        String answer,
        List<SemanticSearchResult> sources,
        List<String> suggestedNextSteps
) {}
