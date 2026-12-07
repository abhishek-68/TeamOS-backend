package com.tos.TeamOS.search.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

class HybridEmbeddingServiceTest {

    private final HybridEmbeddingService embeddingService = new HybridEmbeddingService(
            new ObjectMapper(),
            "",
            "text-embedding-004",
            "https://generativelanguage.googleapis.com/v1beta"
    );

    @Test
    void embedWithoutApiKeyFallsBackToNormalizedLocalSemanticVector() {
        EmbeddingService.EmbeddingResult result = embeddingService.embed("Stripe billing invoice overdue");

        assertEquals(HybridEmbeddingService.LOCAL_MODEL_NAME, result.model());
        assertEquals(256, result.vector().length);

        double normSq = 0.0;
        for (double v : result.vector()) {
            normSq += v * v;
        }
        assertEquals(1.0, Math.sqrt(normSq), 1e-6);
    }

    @Test
    void conceptClusteringRanksRelatedQueriesHigherThanUnrelatedText() {
        double[] query = embeddingService.embedLocal("payment billing blocker");
        double[] relatedDoc = embeddingService.embedLocal("Stripe invoice checkout is delayed");
        double[] unrelatedDoc = embeddingService.embedLocal("Weekly office lunch menu options");

        double relatedSimilarity = embeddingService.cosineSimilarity(query, relatedDoc);
        double unrelatedSimilarity = embeddingService.cosineSimilarity(query, unrelatedDoc);

        assertTrue(relatedSimilarity > unrelatedSimilarity,
                "Expected related billing/delay text (" + relatedSimilarity + ") > unrelated text (" + unrelatedSimilarity + ")");
        assertTrue(relatedSimilarity > 0.25);
    }

    @Test
    void blankInputReturnsZeroVector() {
        EmbeddingService.EmbeddingResult result = embeddingService.embed("   ");
        assertEquals(HybridEmbeddingService.LOCAL_MODEL_NAME, result.model());
        for (double v : result.vector()) {
            assertEquals(0.0, v, 1e-9);
        }
    }
}
