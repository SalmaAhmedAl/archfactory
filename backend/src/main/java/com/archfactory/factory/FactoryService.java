package com.archfactory.factory;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.common.DecisionStatus;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.ado.WorkItemNotFoundException;
import com.archfactory.review.ReviewModels;
import com.archfactory.review.ReviewService;
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

@Service
public class FactoryService {

    private static final Logger log = LoggerFactory.getLogger(FactoryService.class);

    private final AdoWorkItemClient ado;
    private final FactoryPipeline pipeline;
    private final AutomatedFactoryPipeline automatedPipeline;
    private final FactoryRunRepository runs;
    private final ReviewService reviews;
    private final AuditSink auditSink;
    private final ArchFactoryProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;
    private final Executor factoryExecutor;
    private final FactoryBenchmarkSink benchmarks;

    public FactoryService(
            AdoWorkItemClient ado,
            FactoryPipeline pipeline,
            AutomatedFactoryPipeline automatedPipeline,
            FactoryRunRepository runs,
            ReviewService reviews,
            AuditSink auditSink,
            ArchFactoryProperties properties,
            ObjectMapper objectMapper,
            TransactionTemplate transactions,
            @Qualifier("factoryExecutor") Executor factoryExecutor,
            FactoryBenchmarkSink benchmarks
    ) {
        this.ado = ado;
        this.pipeline = pipeline;
        this.automatedPipeline = automatedPipeline;
        this.runs = runs;
        this.reviews = reviews;
        this.auditSink = auditSink;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.transactions = transactions;
        this.factoryExecutor = factoryExecutor;
        this.benchmarks = benchmarks;
    }

    public FactoryModels.FactoryRunView start(String workItemId, String actor) {
        WorkItem item = ado.getWorkItem(workItemId);
        FactoryRun run = transactions.execute(status ->
                runs.save(FactoryRun.running(item, actor, properties.getAi().getModel())));
        UUID id = run.getId();
        factoryExecutor.execute(() -> execute(id, actor));
        return toView(run);
    }

    public FactoryModels.FactoryRunView startAutomated(String workItemId, String actor, String modelId) {
        WorkItem item = ado.getWorkItem(workItemId);
        return startAutomated(item, actor, modelId, null);
    }

    public FactoryModels.FactoryRunView startAutomated(WorkItem item, String actor, String modelId, String deliveryId) {
        if (deliveryId != null && !deliveryId.isBlank()) {
            var existing = runs.findByWebhookDeliveryId(deliveryId);
            if (existing.isPresent()) {
                return toView(existing.get());
            }
        }
        FactoryRun run = transactions.execute(status -> {
            FactoryRun created = FactoryRun.running(item, actor, properties.getAi().getModel());
            created.markAutomated(deliveryId);
            return runs.save(created);
        });
        UUID id = run.getId();
        factoryExecutor.execute(() -> executeAutomated(id, item, actor, modelId));
        return toView(run);
    }

    public FactoryModels.FactoryRunView get(UUID id) {
        return toView(load(id));
    }

    public List<FactoryModels.FactoryRunView> list() {
        return runs.findAllByOrderByCreatedAtDesc().stream().map(this::toView).toList();
    }

    public ReviewModels.ReviewView submitReview(UUID id, String actor) {
        FactoryRun run = load(id);
        if (run.getAdrDraft() == null || run.getAdrDraft().isBlank()) {
            throw ArchFactoryException.conflict("This run has no ADR draft to review");
        }
        if (run.getStatus() == DecisionStatus.FAILED || run.getStatus() == DecisionStatus.RUNNING) {
            throw ArchFactoryException.conflict("Run is " + run.getStatus() + " and cannot be sent to review yet");
        }
        if (run.getLinkedReviewId() != null) {
            throw ArchFactoryException.conflict("This run is already linked to review " + run.getLinkedReviewId());
        }
        ReviewModels.MeasuredReview measured = reviews.createMeasured(run.getAdrDraft(), actor, run.getProviderId());
        ReviewModels.ReviewView review = measured.view();
        transactions.executeWithoutResult(status -> {
            FactoryRun current = load(id);
            current.linkReview(review.id());
            current.applyMetrics(measured.metrics(), review.overallScore(), measured.schemaValid(), measured.errorCount());
        });
        auditSink.append(AuditCommand.of(
                "factory",
                "FACTORY_SUBMIT_REVIEW",
                actor,
                id.toString(),
                review.modelName(),
                run.getWorkItemId(),
                review.id().toString(),
                "SUCCESS"));
        recordBenchmark(load(id), actor, review, measured.metrics(), true);
        return review;
    }

    private void execute(UUID id, String actor) {
        List<FactoryModels.StepView> steps = new ArrayList<>();
        try {
            FactoryModels.FactoryResult result = pipeline.run(load(id).getWorkItemId(), actor, step -> {
                steps.add(step);
                transactions.executeWithoutResult(status -> load(id).replaceSteps(writeSteps(steps)));
            });
            transactions.executeWithoutResult(status -> {
                FactoryRun run = load(id);
                run.complete(result);
                run.applyMetrics(result.metrics(), null, null, null);
                run.replaceSteps(writeSteps(steps));
            });
            recordBenchmark(load(id), actor, null, result.metrics(), false);
            auditSink.append(AuditCommand.of(
                    "factory", "FACTORY_RUN_READY", actor, id.toString(), load(id).getModelName(),
                    load(id).getWorkItemId(), DecisionStatus.PENDING_APPROVAL.name(), "SUCCESS"));
        } catch (RuntimeException ex) {
            fail(id, actor, steps, ex);
        }
    }

    private void executeAutomated(UUID id, WorkItem item, String actor, String modelId) {
        List<FactoryModels.StepView> steps = new ArrayList<>();
        try {
            AutomatedFactoryPipeline.Outcome outcome = automatedPipeline.run(item, actor, modelId, step -> {
                steps.add(step);
                transactions.executeWithoutResult(status -> load(id).replaceSteps(writeSteps(steps)));
            });
            transactions.executeWithoutResult(status -> {
                FactoryRun run = load(id);
                run.complete(new FactoryModels.FactoryResult(
                        item,
                        outcome.plan(),
                        outcome.codeStub(),
                        outcome.adrDraft(),
                        outcome.mergeRequest(),
                        DecisionStatus.PENDING_APPROVAL,
                        outcome.metrics()));
                run.linkReview(outcome.review().view().id());
                run.applyMetrics(
                        outcome.metrics(),
                        outcome.review().view().overallScore(),
                        outcome.review().schemaValid(),
                        outcome.review().errorCount());
                run.replaceSteps(writeSteps(steps));
            });
            FactoryRun saved = load(id);
            recordBenchmark(saved, actor, outcome.review().view(), outcome.metrics(), true);
            String metricLine = "latencyMs=" + saved.getLatencyMs()
                    + " tokens=" + saved.getTotalTokens()
                    + " estimated=" + saved.getTokensEstimated()
                    + " score=" + saved.getAdrScore()
                    + " schemaValid=" + saved.getSchemaValid()
                    + " provider=" + saved.getProviderId()
                    + " model=" + saved.getModelName();
            auditSink.append(AuditCommand.of(
                    "factory",
                    "FACTORY_AUTOMATED_COMPLETE",
                    actor,
                    id.toString(),
                    saved.getModelName(),
                    saved.getWorkItemId(),
                    metricLine,
                    "SUCCESS"));
        } catch (RuntimeException ex) {
            fail(id, actor, steps, ex);
        }
    }

    private void fail(UUID id, String actor, List<FactoryModels.StepView> steps, RuntimeException ex) {
        log.warn("Factory run {} failed ({})", id, ex.getClass().getName());
        String message = safeMessage(ex);
        steps.add(FactoryModels.StepView.failed("PIPELINE", message));
        transactions.executeWithoutResult(status -> {
            FactoryRun run = load(id);
            run.replaceSteps(writeSteps(steps));
            run.fail(message);
        });
        String action = load(id).isAutomated() ? "FACTORY_AUTOMATED_FAILED" : "FACTORY_RUN_FAILED";
        auditSink.append(AuditCommand.of(
                "factory", action, actor, id.toString(), properties.getAi().getModel(),
                load(id).getWorkItemId(), ex.getClass().getSimpleName(), "FAILED"));
    }

    private void recordBenchmark(
            FactoryRun run,
            String actor,
            ReviewModels.ReviewView review,
            RunMetrics metrics,
            boolean scored
    ) {
        String criteria = null;
        if (review != null) {
            try {
                criteria = objectMapper.writeValueAsString(review.items());
            } catch (JsonProcessingException ex) {
                criteria = "[]";
            }
        }
        try {
            benchmarks.record(new FactoryBenchmarkSample(
                run.getId(),
                actor,
                metrics == null ? run.getProviderId() : metrics.providerId(),
                metrics == null || metrics.modelName() == null ? run.getModelName() : metrics.modelName(),
                metrics == null || metrics.local(),
                metrics == null ? 0 : metrics.latencyMs(),
                metrics == null ? 0 : metrics.promptTokens(),
                metrics == null ? 0 : metrics.completionTokens(),
                metrics == null ? 0 : metrics.totalTokens(),
                metrics == null || metrics.tokensEstimated(),
                scored && review != null ? review.overallScore() : null,
                criteria,
                scored ? Boolean.TRUE : null,
                0,
                metrics == null ? null : metrics.routingMode(),
                metrics == null ? null : metrics.routingRationale()));
        } catch (RuntimeException ex) {
            log.warn("Self-benchmark was not recorded ({})", ex.getClass().getName());
        }
    }

    private FactoryRun load(UUID id) {
        return runs.findById(id).orElseThrow(() -> ArchFactoryException.notFound("Factory run not found"));
    }

    private String writeSteps(List<FactoryModels.StepView> steps) {
        try {
            return objectMapper.writeValueAsString(steps);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private FactoryModels.FactoryRunView toView(FactoryRun run) {
        return new FactoryModels.FactoryRunView(
                run.getId(),
                run.getWorkItemId(),
                run.getWorkItemTitle(),
                run.getStatus(),
                run.getPlanMarkdown(),
                run.getCodeStub(),
                run.getAdrDraft(),
                run.getMrUrl(),
                run.getMrLabel(),
                run.getBranchName(),
                readSteps(run.getStepsJson()),
                run.getModelName(),
                run.getCreatedBy(),
                run.getErrorMessage(),
                run.getLinkedReviewId(),
                run.getCreatedAt(),
                run.getUpdatedAt(),
                run.isAutomated(),
                run.getProviderId(),
                run.getLatencyMs(),
                run.getPromptTokens(),
                run.getCompletionTokens(),
                run.getTotalTokens(),
                run.getTokensEstimated(),
                run.getAdrScore(),
                run.getSchemaValid(),
                run.getErrorCount(),
                run.getRoutingMode(),
                run.getRoutingRationale());
    }

    private List<FactoryModels.StepView> readSteps(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String safeMessage(RuntimeException ex) {
        if (ex instanceof WorkItemNotFoundException || ex instanceof ArchFactoryException || ex instanceof IllegalStateException) {
            String message = ex.getMessage();
            if (message != null && message.length() <= 400) {
                return message;
            }
        }
        return "Step failed: " + ex.getClass().getSimpleName();
    }
}
