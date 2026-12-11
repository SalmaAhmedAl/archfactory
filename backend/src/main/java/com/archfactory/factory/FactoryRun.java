package com.archfactory.factory;

import com.archfactory.common.DecisionStatus;
import com.archfactory.integration.ado.WorkItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "factory_run")
public class FactoryRun {

    @Id
    private UUID id;

    @Column(name = "work_item_id", nullable = false, length = 40)
    private String workItemId;

    @Column(name = "work_item_title", nullable = false, length = 500)
    private String workItemTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DecisionStatus status;

    @Column(name = "plan_markdown", columnDefinition = "text")
    private String planMarkdown;

    @Column(name = "code_stub", columnDefinition = "text")
    private String codeStub;

    @Column(name = "adr_draft", columnDefinition = "text")
    private String adrDraft;

    @Column(name = "mr_url", length = 1000)
    private String mrUrl;

    @Column(name = "mr_label", length = 500)
    private String mrLabel;

    @Column(name = "branch_name", length = 255)
    private String branchName;

    @Column(name = "steps_json", columnDefinition = "text")
    private String stepsJson;

    @Column(name = "model_name", nullable = false, length = 255)
    private String modelName;

    @Column(name = "created_by", nullable = false, length = 255)
    private String createdBy;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "linked_review_id")
    private UUID linkedReviewId;

    @Column(name = "automated")
    private Boolean automated;

    @Column(name = "provider_id", length = 100)
    private String providerId;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "tokens_estimated")
    private Boolean tokensEstimated;

    @Column(name = "adr_score")
    private Double adrScore;

    @Column(name = "schema_valid")
    private Boolean schemaValid;

    @Column(name = "error_count")
    private Integer errorCount;

    @Column(name = "routing_mode", length = 40)
    private String routingMode;

    @Column(name = "routing_rationale", columnDefinition = "text")
    private String routingRationale;

    @Column(name = "webhook_delivery_id", length = 120)
    private String webhookDeliveryId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected FactoryRun() {
    }

    public static FactoryRun running(WorkItem item, String actor, String modelName) {
        FactoryRun run = new FactoryRun();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        run.id = UUID.randomUUID();
        run.workItemId = item.id();
        run.workItemTitle = clipTitle(item.title());
        run.status = DecisionStatus.RUNNING;
        run.stepsJson = "[]";
        run.modelName = modelName;
        run.createdBy = actor;
        run.createdAt = now;
        run.updatedAt = now;
        return run;
    }

    public void replaceSteps(String stepsJson) {
        this.stepsJson = stepsJson;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void complete(FactoryModels.FactoryResult result) {
        this.planMarkdown = result.plan();
        this.codeStub = result.codeStub();
        this.adrDraft = result.adrDraft();
        this.mrUrl = result.mergeRequest().url();
        this.mrLabel = result.mergeRequest().label();
        this.branchName = result.mergeRequest().branch();
        this.status = DecisionStatus.PENDING_APPROVAL;
        this.errorMessage = null;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void fail(String message) {
        this.status = DecisionStatus.FAILED;
        this.errorMessage = message;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void decide(DecisionStatus next) {
        this.status = next;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void linkReview(UUID reviewId) {
        this.linkedReviewId = reviewId;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void markAutomated(String deliveryId) {
        this.automated = Boolean.TRUE;
        if (deliveryId != null && !deliveryId.isBlank()) {
            this.webhookDeliveryId = deliveryId.length() <= 120 ? deliveryId : deliveryId.substring(0, 120);
        }
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void applyMetrics(RunMetrics metrics, Double score, Boolean schemaValid, Integer errorCount) {
        if (metrics != null) {
            this.providerId = metrics.providerId();
            if (metrics.modelName() != null && !metrics.modelName().isBlank()) {
                this.modelName = metrics.modelName();
            }
            this.latencyMs = metrics.latencyMs();
            this.promptTokens = metrics.promptTokens();
            this.completionTokens = metrics.completionTokens();
            this.totalTokens = metrics.totalTokens();
            this.tokensEstimated = metrics.tokensEstimated();
            this.routingMode = metrics.routingMode();
            this.routingRationale = metrics.routingRationale();
        }
        this.adrScore = score;
        this.schemaValid = schemaValid;
        this.errorCount = errorCount;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    private static String clipTitle(String title) {
        if (title == null) {
            return "";
        }
        return title.length() <= 500 ? title : title.substring(0, 500);
    }

    public UUID getId() {
        return id;
    }

    public String getWorkItemId() {
        return workItemId;
    }

    public String getWorkItemTitle() {
        return workItemTitle;
    }

    public DecisionStatus getStatus() {
        return status;
    }

    public String getPlanMarkdown() {
        return planMarkdown;
    }

    public String getCodeStub() {
        return codeStub;
    }

    public String getAdrDraft() {
        return adrDraft;
    }

    public String getMrUrl() {
        return mrUrl;
    }

    public String getMrLabel() {
        return mrLabel;
    }

    public String getBranchName() {
        return branchName;
    }

    public String getStepsJson() {
        return stepsJson;
    }

    public String getModelName() {
        return modelName;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public UUID getLinkedReviewId() {
        return linkedReviewId;
    }

    public boolean isAutomated() {
        return Boolean.TRUE.equals(automated);
    }

    public String getProviderId() {
        return providerId;
    }

    public Long getLatencyMs() {
        return latencyMs;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public Boolean getTokensEstimated() {
        return tokensEstimated;
    }

    public Double getAdrScore() {
        return adrScore;
    }

    public Boolean getSchemaValid() {
        return schemaValid;
    }

    public Integer getErrorCount() {
        return errorCount;
    }

    public String getRoutingMode() {
        return routingMode;
    }

    public String getRoutingRationale() {
        return routingRationale;
    }

    public String getWebhookDeliveryId() {
        return webhookDeliveryId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
