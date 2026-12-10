package com.archfactory.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ChecklistDocument(String id, String version, List<ChecklistItem> items) {

    public String forPrompt() {
        StringBuilder builder = new StringBuilder();
        for (ChecklistItem item : items) {
            builder.append("- id=").append(item.id())
                    .append(" | ").append(item.title())
                    .append(" | ").append(item.description())
                    .append(" | scoring: ").append(item.scoringGuidance())
                    .append('\n');
        }
        return builder.toString();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChecklistItem(String id, String title, String description, String scoringGuidance) {
    }
}
