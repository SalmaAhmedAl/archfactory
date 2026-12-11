package com.archfactory.benchmark;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "benchmark_result")
public class BenchmarkResult {

    public static final String SUBJECT_ARCHFACTORY = "ArchFactory";

    @Id
    private UUID id;

    @Column(name = "benchmark_run_id", nullable = false)
    private UUID benchmarkRunId;

    @Column(name = "task_type", nullable = false, length = 40)
    private String taskType;

    @Column(nullable = false, length = 100)
    private String subject;

    @Column(name = "provider_id", nullable = false, length = 100)
    private String providerId;

    @Column(name = "model_name", nullable = false, length = 255)
    private String modelName;

    @Column(name = "local_model", nullable = false)
    private boolean localModel;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "prompt_tokens", nullable = false)
    private int promptTokens;

    @Column(name = "completion_tokens", nullable = false)
    private int completionTokens;

    @Column(name = "total_tokens", nullable = false)
    private int totalTokens;

    @Column(name = "tokens_estimated", nullable = false)
    private boolean tokensEstimated;

    @Column(name = "overall_score")
    private Double overallScore;

    @Column(name = "criterion_scores_json", columnDefinition = "text")
    private String criterionScoresJson;

    @Column(name = "schema_valid")
    private Boolean schemaValid;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    @Column(nullable = false)
    private boolean finished;

    @Column(name = "routing_mode", length = 40)
    private String routingMode;

    @Column(name = "routing_rationale", columnDefinition = "text")
    private String routingRationale;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected BenchmarkResult() {
    }

    public static BenchmarkResult row(
            UUID benchmarkRunId,
            String taskType,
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
            String routingRationale
    ) {
        BenchmarkResult result = new BenchmarkResult();
        result.id = UUID.randomUUID();
        result.benchmarkRunId = benchmarkRunId;
        result.taskType = taskType;
        result.subject = subject;
        result.providerId = providerId == null ? "unknown" : providerId;
        result.modelName = modelName == null ? "unknown" : modelName;
        result.localModel = localModel;
        result.latencyMs = latencyMs;
        result.promptTokens = promptTokens;
        result.completionTokens = completionTokens;
        result.totalTokens = totalTokens;
        result.tokensEstimated = tokensEstimated;
        result.overallScore = overallScore;
        result.criterionScoresJson = criterionScoresJson;
        result.schemaValid = schemaValid;
        result.errorCount = errorCount;
        result.finished = finished;
        result.routingMode = routingMode;
        result.routingRationale = clip(routingRationale);
        result.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        return result;
    }

    private static String clip(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }

    public UUID getId() {
        return id;
    }

    public UUID getBenchmarkRunId() {
        return benchmarkRunId;
    }

    public String getTaskType() {
        return taskType;
    }

    public String getSubject() {
        return subject;
    }

    public String getProviderId() {
        return providerId;
    }

    public String getModelName() {
        return modelName;
    }

    public boolean isLocalModel() {
        return localModel;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public int getTotalTokens() {
        return totalTokens;
    }

    public boolean isTokensEstimated() {
        return tokensEstimated;
    }

    public Double getOverallScore() {
        return overallScore;
    }

    public String getCriterionScoresJson() {
        return criterionScoresJson;
    }

    public Boolean getSchemaValid() {
        return schemaValid;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public boolean isFinished() {
        return finished;
    }

    public String getRoutingMode() {
        return routingMode;
    }

    public String getRoutingRationale() {
        return routingRationale;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
