package dev.zeba.productcatalogservice.dto;

import java.util.List;

// Matches Gemini's answer: one "values" list (768 numbers) per text we sent, in the same order.
public record GeminiEmbeddingResponse(List<Embedding> embeddings) {
    public record Embedding(List<Float> values) {
    }
}