package dev.zeba.productcatalogservice.dto;

// One semantic-search result. score is null when we fell back to the plain search.
public record MeaningHitDto(String name, Double score) {
}