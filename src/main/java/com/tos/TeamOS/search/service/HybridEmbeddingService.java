package com.tos.TeamOS.search.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class HybridEmbeddingService implements EmbeddingService {

    private static final Logger logger = LoggerFactory.getLogger(HybridEmbeddingService.class);
    private static final int LOCAL_DIMENSION = 256;
    private static final int GEMINI_DIMENSION = 768;
    public static final String LOCAL_MODEL_NAME = "local-semantic-v1";

    private static final Map<String, String> CONCEPT_CLUSTERS = Map.ofEntries(
            Map.entry("payment", "concept_billing"),
            Map.entry("payments", "concept_billing"),
            Map.entry("billing", "concept_billing"),
            Map.entry("invoice", "concept_billing"),
            Map.entry("checkout", "concept_billing"),
            Map.entry("stripe", "concept_billing"),
            Map.entry("delay", "concept_delay"),
            Map.entry("delayed", "concept_delay"),
            Map.entry("overdue", "concept_delay"),
            Map.entry("late", "concept_delay"),
            Map.entry("blocker", "concept_delay"),
            Map.entry("blocked", "concept_delay"),
            Map.entry("stuck", "concept_delay"),
            Map.entry("auth", "concept_auth"),
            Map.entry("login", "concept_auth"),
            Map.entry("signup", "concept_auth"),
            Map.entry("jwt", "concept_auth"),
            Map.entry("token", "concept_auth"),
            Map.entry("security", "concept_auth"),
            Map.entry("password", "concept_auth"),
            Map.entry("meeting", "concept_meeting"),
            Map.entry("sync", "concept_meeting"),
            Map.entry("standup", "concept_meeting"),
            Map.entry("agenda", "concept_meeting"),
            Map.entry("notes", "concept_meeting"),
            Map.entry("document", "concept_doc"),
            Map.entry("doc", "concept_doc"),
            Map.entry("spec", "concept_doc"),
            Map.entry("rfc", "concept_doc"),
            Map.entry("architecture", "concept_doc"),
            Map.entry("bug", "concept_bug"),
            Map.entry("fix", "concept_bug"),
            Map.entry("crash", "concept_bug"),
            Map.entry("error", "concept_bug"),
            Map.entry("exception", "concept_bug")
    );

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String embeddingModel;
    private final String baseUrl;

    public HybridEmbeddingService(
            ObjectMapper objectMapper,
            @Value("${ai.gemini.api-key:}") String apiKey,
            @Value("${ai.gemini.embedding-model:text-embedding-004}") String embeddingModel,
            @Value("${ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.embeddingModel = embeddingModel;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @Override
    public EmbeddingResult embed(String text) {
        String normalized = text != null ? text.trim() : "";
        if (normalized.isEmpty()) {
            return new EmbeddingResult(new double[LOCAL_DIMENSION], LOCAL_MODEL_NAME);
        }

        if (!apiKey.isEmpty()) {
            double[] geminiVector = tryGeminiEmbed(normalized);
            if (geminiVector != null) {
                return new EmbeddingResult(geminiVector, embeddingModel);
            }
        }

        return new EmbeddingResult(embedLocal(normalized), LOCAL_MODEL_NAME);
    }

    @Override
    public double[] embedLocal(String text) {
        double[] vector = new double[LOCAL_DIMENSION];
        if (text == null || text.isBlank()) {
            return vector;
        }

        String lower = text.toLowerCase(Locale.ROOT);
        String[] tokens = lower.split("[^a-z0-9]+");
        for (String token : tokens) {
            if (token.length() < 2) continue;
            addFeature(vector, "w:" + token, 1.5);
            String stem = simpleStem(token);
            if (!stem.equals(token)) {
                addFeature(vector, "s:" + stem, 1.2);
            }
            String concept = CONCEPT_CLUSTERS.get(token);
            if (concept != null) {
                addFeature(vector, "c:" + concept, 2.0);
            }
            if (token.length() >= 4) {
                for (int i = 0; i <= token.length() - 3; i++) {
                    addFeature(vector, "g:" + token.substring(i, i + 3), 0.35);
                }
            }
        }

        normalizeL2(vector);
        return vector;
    }

    @Override
    public double cosineSimilarity(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private double[] tryGeminiEmbed(String text) {
        try {
            String endpoint = baseUrl + "/models/" + embeddingModel + ":embedContent?key=" + apiKey;
            Map<String, Object> body = Map.of(
                    "content", Map.of("parts", List.of(Map.of("text", truncate(text, 8000)))),
                    "outputDimensionality", GEMINI_DIMENSION
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                logger.warn("Gemini embedding HTTP {}; using local semantic vector", response.statusCode());
                return null;
            }

            JsonNode values = objectMapper.readTree(response.body()).path("embedding").path("values");
            if (!values.isArray() || values.isEmpty()) {
                return null;
            }
            double[] vec = new double[values.size()];
            for (int i = 0; i < values.size(); i++) {
                vec[i] = values.get(i).asDouble();
            }
            normalizeL2(vec);
            return vec;
        } catch (Exception ex) {
            logger.warn("Gemini embedding failed ({}); using local semantic vector", ex.getMessage());
            return null;
        }
    }

    private void addFeature(double[] vector, String feature, double weight) {
        int hash = feature.hashCode();
        int index = Math.floorMod(hash, LOCAL_DIMENSION);
        double sign = ((hash >>> 16) & 1) == 0 ? 1.0 : -1.0;
        vector[index] += sign * weight;
    }

    private void normalizeL2(double[] vector) {
        double sumSq = 0.0;
        for (double v : vector) {
            sumSq += v * v;
        }
        if (sumSq <= 0.0) return;
        double norm = Math.sqrt(sumSq);
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= norm;
        }
    }

    private String simpleStem(String token) {
        if (token.length() > 5 && token.endsWith("ing")) return token.substring(0, token.length() - 3);
        if (token.length() > 4 && token.endsWith("ed")) return token.substring(0, token.length() - 2);
        if (token.length() > 4 && token.endsWith("es")) return token.substring(0, token.length() - 2);
        if (token.length() > 3 && token.endsWith("s")) return token.substring(0, token.length() - 1);
        return token;
    }

    private String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}
