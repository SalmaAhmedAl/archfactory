package com.archfactory.review;

import com.archfactory.common.DecisionStatus;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ReviewModels {

    private ReviewModels() {
    }

    public record CreateReviewRequest(@NotBlank @Size(max = 100000) String markdown) {
    }

    public record ItemScore(String itemId, String title, int score, String comment) {
    }

    public record ReviewScore(String summary, double overallScore, List<ItemScore> items) {
    }

    public record ReviewView(
            UUID id,
            String title,
            DecisionStatus status,
            double overallScore,
            String summary,
            List<ItemScore> items,
            String modelName,
            String checklistId,
            String createdBy,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        public static ReviewView from(AdrReview review, ReviewScore score) {
            return new ReviewView(
                    review.getId(),
                    review.getTitle(),
                    review.getStatus(),
                    score.overallScore(),
                    score.summary(),
                    score.items(),
                    review.getModelName(),
                    review.getChecklistId(),
                    review.getCreatedBy(),
            review.getCreatedAt(),
            review.getUpdatedAt());
        }
    }

    public record MeasuredReview(ReviewView view, com.archfactory.factory.RunMetrics metrics, boolean schemaValid, int errorCount) {
    }

    public record SampleAdr(String filename, String markdown) {
    }

    public static String titleFrom(String markdown) {
        for (String line : markdown.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("# ")) {
                String title = trimmed.substring(2).trim();
                if (!title.isEmpty()) {
                    return title.length() > 500 ? title.substring(0, 500) : title;
                }
            }
        }
        return "Untitled ADR";
    }

    public static ReviewScore parseStored(JsonNode node) {
        String summary = node.path("summary").asText("");
        double overall = node.path("overallScore").asDouble();
        List<ItemScore> items = new java.util.ArrayList<>();
        for (JsonNode item : node.path("items")) {
            items.add(new ItemScore(
                    item.path("itemId").asText(),
                    item.path("title").asText(),
                    item.path("score").asInt(),
                    item.path("comment").asText()));
        }
        return new ReviewScore(summary, overall, List.copyOf(items));
    }
}
