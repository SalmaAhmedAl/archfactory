package com.archfactory.integration.ado;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkItem(String id, String title, String description, List<String> acceptanceCriteria) {

    public WorkItem {
        acceptanceCriteria = acceptanceCriteria == null ? List.of() : List.copyOf(acceptanceCriteria);
    }

    public String forPrompt() {
        StringBuilder builder = new StringBuilder();
        builder.append("id: ").append(id).append('\n');
        builder.append("title: ").append(title).append('\n');
        builder.append("description: ").append(description).append('\n');
        builder.append("acceptance criteria:\n");
        for (String criterion : acceptanceCriteria) {
            builder.append("- ").append(criterion).append('\n');
        }
        return builder.toString();
    }
}
