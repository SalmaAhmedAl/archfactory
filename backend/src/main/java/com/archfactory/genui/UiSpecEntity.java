package com.archfactory.genui;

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
@Table(name = "ui_spec")
public class UiSpecEntity {

    @Id
    private UUID id;

    @Column(name = "lineage_id", nullable = false)
    private UUID lineageId;

    @Column(nullable = false)
    private int version;

    @Column(nullable = false, columnDefinition = "text")
    private String prompt;

    @Column(name = "spec_json", nullable = false, columnDefinition = "text")
    private String specJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DecisionStatus status;

    @Column(name = "model_name", nullable = false, length = 255)
    private String modelName;

    @Column(name = "created_by", nullable = false, length = 255)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected UiSpecEntity() {
    }

    public static UiSpecEntity pending(
            UUID lineageId,
            int version,
            String prompt,
            String specJson,
            String modelName,
            String actor
    ) {
        UiSpecEntity entity = new UiSpecEntity();
        entity.id = UUID.randomUUID();
        entity.lineageId = lineageId == null ? entity.id : lineageId;
        entity.version = version;
        entity.prompt = prompt;
        entity.specJson = specJson;
        entity.status = DecisionStatus.PENDING_APPROVAL;
        entity.modelName = modelName;
        entity.createdBy = actor;
        entity.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        return entity;
    }

    public void decide(DecisionStatus next) {
        this.status = next;
    }

    public UUID getId() {
        return id;
    }

    public UUID getLineageId() {
        return lineageId;
    }

    public int getVersion() {
        return version;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getSpecJson() {
        return specJson;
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
}
