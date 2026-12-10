package com.archfactory.genui;

import com.archfactory.common.DecisionStatus;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class GenUiModels {

    private GenUiModels() {
    }

    public record CreateSpecRequest(@NotBlank @Size(max = 8000) String description) {
    }

    public record RefineRequest(@NotBlank @Size(max = 8000) String instruction) {
    }

    public record SpecView(
            UUID id,
            UUID lineageId,
            int version,
            String prompt,
            JsonNode spec,
            DecisionStatus status,
            String modelName,
            String createdBy,
            OffsetDateTime createdAt
    ) {
    }
}
