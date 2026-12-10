package com.archfactory.review;

import com.archfactory.common.DecisionStatus;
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
@Table(name = "adr_review")
public class AdrReview {

    @Id
    private UUID id;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(name = "adr_markdown", nullable = false, columnDefinition = "text")
    private String adrMarkdown;

    @Column(name = "checklist_id", nullable = false, length = 100)
    private String checklistId;

    @Column(name = "overall_score", nullable = false)
    private double overallScore;

    @Column(name = "result_json", nullable = false, columnDefinition = "text")
    private String resultJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DecisionStatus status;

    @Column(name = "model_name", nullable = false, length = 255)
    private String modelName;

    @Column(name = "created_by", nullable = false, length = 255)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected AdrReview() {
    }

    public static AdrReview pending(
            String title,
            String markdown,
            String checklistId,
            double overallScore,
            String resultJson,
            String modelName,
            String actor
    ) {
        AdrReview review = new AdrReview();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        review.id = UUID.randomUUID();
        review.title = title;
        review.adrMarkdown = markdown;
        review.checklistId = checklistId;
        review.overallScore = overallScore;
        review.resultJson = resultJson;
        review.status = DecisionStatus.PENDING_APPROVAL;
        review.modelName = modelName;
        review.createdBy = actor;
        review.createdAt = now;
        review.updatedAt = now;
        return review;
    }

    public void decide(DecisionStatus next) {
        this.status = next;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getAdrMarkdown() {
        return adrMarkdown;
    }

    public String getChecklistId() {
        return checklistId;
    }

    public double getOverallScore() {
        return overallScore;
    }

    public String getResultJson() {
        return resultJson;
    }

    public DecisionStatus getStatus() {
        return status;
    }

    public String getModelName() {
        return modelName;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
