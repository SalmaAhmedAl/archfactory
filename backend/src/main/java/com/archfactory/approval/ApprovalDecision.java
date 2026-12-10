package com.archfactory.approval;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "approval_decision")
public class ApprovalDecision {

    @Id
    private UUID id;

    @Column(name = "target_type", nullable = false, length = 40)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(nullable = false, length = 20)
    private String decision;

    @Column(name = "reviewer_name", nullable = false, length = 200)
    private String reviewerName;

    @Column(columnDefinition = "text")
    private String comment;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ApprovalDecision() {
    }

    public static ApprovalDecision create(
            ApprovalTargetType type,
            UUID targetId,
            String decision,
            String reviewerName,
            String comment,
            OffsetDateTime createdAt
    ) {
        ApprovalDecision row = new ApprovalDecision();
        row.id = UUID.randomUUID();
        row.targetType = type.name();
        row.targetId = targetId;
        row.decision = decision;
        row.reviewerName = reviewerName;
        row.comment = comment;
        row.createdAt = createdAt;
        return row;
    }

    public UUID getId() {
        return id;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getDecision() {
        return decision;
    }

    public String getReviewerName() {
        return reviewerName;
    }

    public String getComment() {
        return comment;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
