package com.archfactory.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

@Entity
@Immutable
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "timestamp", nullable = false)
    private OffsetDateTime timestamp;

    @Column(nullable = false, length = 255)
    private String actor;

    @Column(name = "action_type", nullable = false, length = 100)
    private String actionType;

    @Column(nullable = false, length = 100)
    private String module;

    @Column(name = "target_id", length = 255)
    private String targetId;

    @Column(name = "model_name", length = 255)
    private String modelName;

    @Column(name = "input_sha256", length = 64)
    private String inputSha256;

    @Column(name = "output_sha256", length = 64)
    private String outputSha256;

    @Column(nullable = false, length = 50)
    private String status;

    protected AuditEvent() {
    }

    public static AuditEvent from(AuditRecord record) {
        AuditEvent event = new AuditEvent();
        event.timestamp = record.timestamp();
        event.actor = record.actor();
        event.actionType = record.actionType();
        event.module = record.module();
        event.targetId = record.targetId();
        event.modelName = record.modelName();
        event.inputSha256 = record.inputSha256();
        event.outputSha256 = record.outputSha256();
        event.status = record.status();
        return event;
    }

    public AuditRecord toRecord() {
        return new AuditRecord(id, timestamp, actor, actionType, module, targetId, modelName, inputSha256, outputSha256, status);
    }

    public Long getId() {
        return id;
    }

    public OffsetDateTime getTimestamp() {
        return timestamp;
    }

    public String getActor() {
        return actor;
    }

    public String getActionType() {
        return actionType;
    }

    public String getModule() {
        return module;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getModelName() {
        return modelName;
    }

    public String getInputSha256() {
        return inputSha256;
    }

    public String getOutputSha256() {
        return outputSha256;
    }

    public String getStatus() {
        return status;
    }
}
