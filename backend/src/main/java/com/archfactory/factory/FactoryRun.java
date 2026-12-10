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

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
