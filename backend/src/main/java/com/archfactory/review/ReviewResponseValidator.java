package com.archfactory.review;

import com.archfactory.support.JsonPayloads;
import com.archfactory.support.UnsafeText;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ReviewResponseValidator {

    private final ObjectMapper objectMapper;

    public ReviewResponseValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Outcome parse(String raw, ChecklistDocument checklist) {
        JsonNode root;
        try {
            root = objectMapper.readTree(JsonPayloads.extract(raw));
        } catch (Exception ex) {
            return Outcome.failure(List.of("Response is not a JSON object"));
        }
        if (root == null || !root.isObject()) {
            return Outcome.failure(List.of("Response is not a JSON object"));
        }
        List<String> errors = new ArrayList<>();
        errors.addAll(UnsafeText.findProblems(root));
        String summary = text(root.get("summary"));
        if (summary.isBlank()) {
            errors.add("summary is required");
        } else if (summary.length() > 2000) {
            errors.add("summary is too long");
        }
        JsonNode itemsNode = root.get("items");
        Map<String, ReviewModels.ItemScore> byId = new LinkedHashMap<>();
        if (itemsNode == null || !itemsNode.isArray()) {
            errors.add("items must be an array");
        } else {
            for (JsonNode item : itemsNode) {
                if (!item.isObject()) {
                    errors.add("each item must be an object");
                    continue;
                }
                String itemId = text(item.get("itemId"));
                if (itemId.isBlank() && item.has("id")) {
                    itemId = text(item.get("id"));
                }
                JsonNode scoreNode = item.get("score");
                String comment = text(item.get("comment"));
                if (itemId.isBlank()) {
                    errors.add("itemId is required");
                    continue;
                }
                if (byId.containsKey(itemId)) {
                    errors.add("duplicate item " + itemId);
                    continue;
                }
                if (scoreNode == null || !scoreNode.isIntegralNumber()) {
                    errors.add(itemId + " score must be an integer from 0 to 5");
                    continue;
                }
                int score = scoreNode.intValue();
                if (score < 0 || score > 5) {
                    errors.add(itemId + " score must be an integer from 0 to 5");
                    continue;
                }
                if (comment.isBlank()) {
                    errors.add(itemId + " comment is required");
                    continue;
                }
                if (comment.length() > 1500) {
                    errors.add(itemId + " comment is too long");
                    continue;
                }
                byId.put(itemId, new ReviewModels.ItemScore(itemId, "", score, comment));
            }
        }
        List<ReviewModels.ItemScore> ordered = new ArrayList<>();
        for (ChecklistDocument.ChecklistItem expected : checklist.items()) {
            ReviewModels.ItemScore score = byId.remove(expected.id());
            if (score == null) {
                errors.add("missing checklist item " + expected.id());
            } else {
                ordered.add(new ReviewModels.ItemScore(expected.id(), expected.title(), score.score(), score.comment()));
            }
        }
        for (String extra : byId.keySet()) {
            errors.add("unknown checklist item " + extra);
        }
        JsonNode overallNode = root.get("overallScore");
        Double overall = null;
        if (overallNode != null && !overallNode.isNull()) {
            if (!overallNode.isNumber()) {
                errors.add("overallScore must be a number from 0 to 5");
            } else {
                double value = overallNode.doubleValue();
                if (value < 0 || value > 5) {
                    errors.add("overallScore must be a number from 0 to 5");
                } else {
                    overall = Math.round(value * 100.0) / 100.0;
                }
            }
        }
        if (!errors.isEmpty()) {
            return Outcome.failure(List.copyOf(errors));
        }
        if (overall == null) {
            overall = Math.round(average(ordered) * 100.0) / 100.0;
        }
        return Outcome.success(new ReviewModels.ReviewScore(summary, overall, List.copyOf(ordered)));
    }

    private static double average(List<ReviewModels.ItemScore> items) {
        if (items.isEmpty()) {
            return 0;
        }
        int sum = 0;
        for (ReviewModels.ItemScore item : items) {
            sum += item.score();
        }
        return (double) sum / items.size();
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return "";
        }
        return node.asText("").trim();
    }

    public record Outcome(ReviewModels.ReviewScore score, List<String> errors) {
        public static Outcome success(ReviewModels.ReviewScore score) {
            return new Outcome(score, List.of());
        }

        public static Outcome failure(List<String> errors) {
            return new Outcome(null, errors);
        }

        public boolean ok() {
            return score != null;
        }

        public String errorText() {
            return String.join("; ", errors);
        }
    }
}
