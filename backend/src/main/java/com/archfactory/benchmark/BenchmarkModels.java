package com.archfactory.benchmark;

import com.archfactory.ai.RoutingDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class BenchmarkModels {

    private BenchmarkModels() {
    }

    public record BenchmarkRequest(
            @NotBlank @Size(max = 40) String task,
            @Size(min = 2, max = 8) List<@NotBlank @Size(max = 80) String> modelIds,
            boolean dryRun,
            @Size(max = 100000) String markdown,
            @Size(max = 40) String workItemId
    ) {
    }

    public record ResultView(
            UUID id,
            String subject,
            String providerId,
            String modelName,
            boolean localModel,
            long latencyMs,
            int promptTokens,
            int completionTokens,
            int totalTokens,
            boolean tokensEstimated,
            Double overallScore,
            String criterionScoresJson,
            Boolean schemaValid,
            int errorCount,
            boolean finished,
            String routingMode,
            String routingRationale,
            OffsetDateTime createdAt
    ) {
        static ResultView from(BenchmarkResult result) {
            return new ResultView(
                    result.getId(),
                    result.getSubject(),
                    result.getProviderId(),
                    result.getModelName(),
                    result.isLocalModel(),
                    result.getLatencyMs(),
                    result.getPromptTokens(),
                    result.getCompletionTokens(),
                    result.getTotalTokens(),
                    result.isTokensEstimated(),
                    result.getOverallScore(),
                    result.getCriterionScoresJson(),
                    result.getSchemaValid(),
                    result.getErrorCount(),
                    result.isFinished(),
                    result.getRoutingMode(),
                    result.getRoutingRationale(),
                    result.getCreatedAt());
        }
    }

    public record RunView(
            UUID id,
            String taskType,
            boolean dryRun,
            boolean selfBenchmark,
            String status,
            UUID sourceFactoryRunId,
            String createdBy,
            OffsetDateTime createdAt,
            List<ResultView> results,
            double passRate
    ) {
    }

    public record TrendPoint(
            UUID id,
            UUID sourceFactoryRunId,
            String providerId,
            String modelName,
            Double overallScore,
            Boolean schemaValid,
            int errorCount,
            long latencyMs,
            int totalTokens,
            boolean tokensEstimated,
            OffsetDateTime createdAt
    ) {
    }

    public record RoutingView(
            String routingMode,
            String activeProviderId,
            String activeModel,
            boolean activeLocal,
            String rationale,
            String autoProviderId,
            String autoModel,
            String autoRationale
    ) {
        static RoutingView from(String configuredMode, RoutingDecision active, RoutingDecision auto) {
            return new RoutingView(
                    configuredMode,
                    active.providerId(),
                    active.modelName(),
                    active.local(),
                    active.rationale(),
                    auto.providerId(),
                    auto.modelName(),
                    auto.rationale());
        }
    }

    public record ProviderView(String id, String kind, String model, boolean local, boolean approved, boolean selectable) {
    }

    public record BoardView(RunView latestComparison, List<TrendPoint> archFactoryTrend, RoutingView routing) {
    }
}
