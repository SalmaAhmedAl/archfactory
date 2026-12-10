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
    private final FactoryRunRepository runs;
    private final ReviewService reviews;
    private final AuditSink auditSink;
    private final ArchFactoryProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;
    private final Executor factoryExecutor;

    public FactoryService(
            AdoWorkItemClient ado,
            FactoryPipeline pipeline,
            FactoryRunRepository runs,
            ReviewService reviews,
            AuditSink auditSink,
            ArchFactoryProperties properties,
            ObjectMapper objectMapper,
            TransactionTemplate transactions,
            @Qualifier("factoryExecutor") Executor factoryExecutor
    ) {
        this.ado = ado;
        this.pipeline = pipeline;
        this.runs = runs;
        this.reviews = reviews;
        this.auditSink = auditSink;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.transactions = transactions;
        this.factoryExecutor = factoryExecutor;
    }

    public FactoryModels.FactoryRunView start(String workItemId, String actor) {
        WorkItem item = ado.getWorkItem(workItemId);
        FactoryRun run = transactions.execute(status ->
                runs.save(FactoryRun.running(item, actor, properties.getAi().getModel())));
        UUID id = run.getId();
        factoryExecutor.execute(() -> execute(id, actor));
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
        ReviewModels.ReviewView review = reviews.create(run.getAdrDraft(), actor);
        transactions.executeWithoutResult(status -> load(id).linkReview(review.id()));
        auditSink.append(AuditCommand.of(
                "factory",
                "FACTORY_SUBMIT_REVIEW",
                actor,
                id.toString(),
                null,
                run.getWorkItemId(),
                review.id().toString(),
                "SUCCESS"));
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
                run.replaceSteps(writeSteps(steps));
            });
            auditSink.append(AuditCommand.of(
                    "factory", "FACTORY_RUN_READY", actor, id.toString(), properties.getAi().getModel(),
                    load(id).getWorkItemId(), DecisionStatus.PENDING_APPROVAL.name(), "SUCCESS"));
        } catch (RuntimeException ex) {
            log.warn("Factory run {} failed ({})", id, ex.getClass().getName());
            String message = safeMessage(ex);
            steps.add(FactoryModels.StepView.failed("PIPELINE", message));
            transactions.executeWithoutResult(status -> {
                FactoryRun run = load(id);
                run.replaceSteps(writeSteps(steps));
                run.fail(message);
            });
            auditSink.append(AuditCommand.of(
                    "factory", "FACTORY_RUN_FAILED", actor, id.toString(), properties.getAi().getModel(),
                    load(id).getWorkItemId(), ex.getClass().getSimpleName(), "FAILED"));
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
                run.getUpdatedAt());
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
