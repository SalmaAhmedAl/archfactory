package com.archfactory.factory;

import com.archfactory.common.DecisionStatus;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.DraftMergeRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class FactoryModels {

    private FactoryModels() {
    }

    public record StartRunRequest(
            @NotBlank @Size(max = 40) String workItemId,
            @Size(max = 80) String modelId
    ) {
        public StartRunRequest(String workItemId) {
            this(workItemId, null);
        }
    }

    public record StepView(String name, String status, String detail, OffsetDateTime at) {
        public static StepView ok(String name, String detail) {
            return new StepView(name, "SUCCEEDED", detail, OffsetDateTime.now(java.time.ZoneOffset.UTC));
        }

        public static StepView failed(String name, String detail) {
            return new StepView(name, "FAILED", detail, OffsetDateTime.now(java.time.ZoneOffset.UTC));
        }
    }

    public record FactoryResult(
            WorkItem workItem,
            String plan,
            String codeStub,
            String adrDraft,
            DraftMergeRequest mergeRequest,
            DecisionStatus status,
            RunMetrics metrics
    ) {
    }

    public record FactoryRunView(
            UUID id,
            String workItemId,
            String workItemTitle,
            DecisionStatus status,
            String planMarkdown,
            String codeStub,
            String adrDraft,
            String mrUrl,
            String mrLabel,
            String branchName,
            List<StepView> steps,
            String modelName,
            String createdBy,
            String errorMessage,
            UUID linkedReviewId,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            boolean automated,
            String providerId,
            Long latencyMs,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            Boolean tokensEstimated,
            Double adrScore,
            Boolean schemaValid,
            Integer errorCount,
            String routingMode,
            String routingRationale
    ) {
    }
}
