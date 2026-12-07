package com.tos.TeamOS.search.controller;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.security.JwtConfiguration;
import com.tos.TeamOS.auth.security.SecurityApiExceptionHandler;
import com.tos.TeamOS.auth.security.SecurityConfiguration;
import com.tos.TeamOS.auth.service.JwtService;
import com.tos.TeamOS.search.dto.RagAnswerResponse;
import com.tos.TeamOS.search.dto.ReindexResponse;
import com.tos.TeamOS.search.dto.SemanticSearchResult;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.search.service.SemanticSearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = SemanticSearchController.class,
        properties = {
                "jwt.secret=test-only-signing-key-with-at-least-32-bytes",
                "jwt.issuer=https://teamos.local"
        })
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
        SemanticSearchControllerTest.TestSecurityConfig.class})
class SemanticSearchControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private SemanticSearchService semanticSearchService;

    private String bearerToken;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
        bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
    }

    @Test
    void reindexSemanticAndRagEndpointsReturnExpectedPayloads() throws Exception {
        SemanticSearchResult hit = new SemanticSearchResult(
                KnowledgeSourceType.TASK,
                201L,
                100L,
                "Fix Stripe webhook retry",
                "Prevent duplicate invoices during timeout",
                0.842,
                "local-semantic-v1",
                LocalDateTime.now()
        );

        when(semanticSearchService.reindexWorkspace(10L, "ada@example.com"))
                .thenReturn(new ReindexResponse(10L, 12, "local-semantic-v1"));
        when(semanticSearchService.search(eq(10L), any(), eq("ada@example.com")))
                .thenReturn(List.of(hit));
        when(semanticSearchService.ragAsk(eq(10L), any(), eq("ada@example.com")))
                .thenReturn(new RagAnswerResponse(
                        "local-rag",
                        "local-semantic-v1",
                        "Top cited item is [TASK #201].",
                        List.of(hit),
                        List.of("Review webhook logs")
                ));

        mockMvc.perform(post("/api/v1/workspaces/10/search/reindex")
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indexedCount").value(12))
                .andExpect(jsonPath("$.embeddingModel").value("local-semantic-v1"));

        mockMvc.perform(post("/api/v1/workspaces/10/search/semantic")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "query": "payment failure"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sourceType").value("TASK"))
                .andExpect(jsonPath("$[0].similarityScore").value(0.842));

        mockMvc.perform(post("/api/v1/workspaces/10/search/rag")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Why are invoices failing?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("local-rag"))
                .andExpect(jsonPath("$.sources[0].sourceId").value(201));
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/workspaces/10/search/reindex"))
                .andExpect(status().isUnauthorized());
    }
}
