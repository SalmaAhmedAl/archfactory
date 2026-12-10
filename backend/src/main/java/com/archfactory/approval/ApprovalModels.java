package com.archfactory.approval;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class ApprovalModels {

    private ApprovalModels() {
    }

    public record ApprovalRequest(
            @NotBlank String decision,
            @NotBlank @Size(max = 200) String reviewerName,
            @Size(max = 2000) String comment
    ) {
    }

    public record ApprovalView(
            UUID id,
            String targetType,
            UUID targetId,
            String decision,
            String reviewerName,
            String comment,
            String resultingStatus,
            String note,
            OffsetDateTime createdAt
    ) {
    }
}
