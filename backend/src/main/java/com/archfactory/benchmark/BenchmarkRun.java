package com.archfactory.benchmark;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "benchmark_run")
public class BenchmarkRun {

    @Id
    private UUID id;

    @Column(name = "task_type", nullable = false, length = 40)
    private String taskType;

    @Column(name = "dry_run", nullable = false)
    private boolean dryRun;

    @Column(name = "self_benchmark", nullable = false)
    private boolean selfBenchmark;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "source_factory_run_id")
    private UUID sourceFactoryRunId;

    @Column(name = "input_sha256", length = 64)
    private String inputSha256;

    @Column(name = "created_by", nullable = false, length = 255)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected BenchmarkRun() {
    }

    public static BenchmarkRun start(
            String taskType,
            boolean dryRun,
            boolean selfBenchmark,
            UUID sourceFactoryRunId,
            String inputSha256,
            String actor
    ) {
        BenchmarkRun run = new BenchmarkRun();
        run.id = UUID.randomUUID();
        run.taskType = taskType;
        run.dryRun = dryRun;
        run.selfBenchmark = selfBenchmark;
        run.status = "COMPLETED";
        run.sourceFactoryRunId = sourceFactoryRunId;
        run.inputSha256 = inputSha256;
        run.createdBy = actor;
        run.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        return run;
    }

    public UUID getId() {
        return id;
    }

    public String getTaskType() {
        return taskType;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public boolean isSelfBenchmark() {
        return selfBenchmark;
    }

    public String getStatus() {
        return status;
    }

    public UUID getSourceFactoryRunId() {
        return sourceFactoryRunId;
    }

    public String getInputSha256() {
        return inputSha256;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
