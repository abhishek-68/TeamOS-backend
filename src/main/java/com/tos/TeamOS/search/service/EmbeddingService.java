package com.tos.TeamOS.search.service;

public interface EmbeddingService {

    record EmbeddingResult(double[] vector, String model) {}

    EmbeddingResult embed(String text);

    double[] embedLocal(String text);

    double cosineSimilarity(double[] a, double[] b);
}
