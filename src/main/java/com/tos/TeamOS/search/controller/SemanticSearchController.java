package com.tos.TeamOS.search.controller;

import com.tos.TeamOS.search.dto.*;
import com.tos.TeamOS.search.service.SemanticSearchService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/search")
public class SemanticSearchController {

    private final SemanticSearchService semanticSearchService;

    public SemanticSearchController(SemanticSearchService semanticSearchService) {
        this.semanticSearchService = semanticSearchService;
    }

    @PostMapping("/reindex")
    public ReindexResponse reindexWorkspace(
            @PathVariable Long workspaceId,
            Authentication authentication) {
        return semanticSearchService.reindexWorkspace(workspaceId, authentication.getName());
    }

    @PostMapping("/semantic")
    public List<SemanticSearchResult> search(
            @PathVariable Long workspaceId,
            @Valid @RequestBody SemanticSearchRequest request,
            Authentication authentication) {
        return semanticSearchService.search(workspaceId, request, authentication.getName());
    }

    @PostMapping("/rag")
    public RagAnswerResponse ragAsk(
            @PathVariable Long workspaceId,
            @Valid @RequestBody RagQuestionRequest request,
            Authentication authentication) {
        return semanticSearchService.ragAsk(workspaceId, request, authentication.getName());
    }
}
