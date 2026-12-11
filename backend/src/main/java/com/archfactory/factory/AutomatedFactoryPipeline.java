package com.archfactory.factory;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiCompletion;
import com.archfactory.ai.AiGateway;
import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.common.DecisionStatus;
import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.DraftMergeRequest;
import com.archfactory.integration.gitlab.GitLabClient;
import com.archfactory.integration.gitlab.OpenDraftRequest;
import com.archfactory.review.ReviewModels;
import com.archfactory.review.ReviewService;
import com.archfactory.support.JsonPayloads;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Full factory loop: load, draft, review, metrics, simulated draft MR, then stop for a human.
 * The manual {@link FactoryPipeline#run} path is unchanged.
 */
public class AutomatedFactoryPipeline {

    private final AdoWorkItemClient ado;
    private final AiGateway aiGateway;
    private final GitLabClient gitLab;
    private final AuditSink auditSink;
    private final AdrTemplateLoader templates;
    private final ReviewService reviews;

    public AutomatedFactoryPipeline(
            AdoWorkItemClient ado,
            AiGateway aiGateway,
            GitLabClient gitLab,
            AuditSink auditSink,
            AdrTemplateLoader templates,
            ReviewService reviews
    ) {
        this.ado = ado;
        this.aiGateway = aiGateway;
        this.gitLab = gitLab;
        this.auditSink = auditSink;
        this.templates = templates;
        this.reviews = reviews;
    }

    public Outcome run(WorkItem item, String actor, String modelId, Consumer<FactoryModels.StepView> onStep) {
        auditSink.append(AuditCommand.of(
                "factory", "FACTORY_FETCH_WORK_ITEM", actor, item.id(), null,
                item.id() + "\n" + item.title(), item.title(), "SUCCESS"));
        onStep.accept(FactoryModels.StepView.ok("FETCH_WORK_ITEM", "Loaded " + item.id() + " — " + item.title()));

        RunMetrics metrics = RunMetrics.empty();
        AiCompletion planCompletion = aiGateway.completeMeasured(new AiCall(
                "factory", "FACTORY_PLAN", actor, item.id(), FactoryPrompts.plan(item), false, modelId, "FACTORY"));
        metrics = metrics.plus(planCompletion);
        String pinned = planCompletion.providerId();
        String plan = clip(JsonPayloads.stripFence(planCompletion.content()));
        onStep.accept(FactoryModels.StepView.ok("GENERATE_PLAN", "Implementation plan generated"));

        AiCompletion codeCompletion = aiGateway.completeMeasured(new AiCall(
                "factory", "FACTORY_CODE", actor, item.id(), FactoryPrompts.code(item, plan), false, pinned, "FACTORY"));
        metrics = metrics.plus(codeCompletion);
        String code = clip(FactoryPipeline.CODE_HEADER + JsonPayloads.stripFence(codeCompletion.content()));
        onStep.accept(FactoryModels.StepView.ok("GENERATE_CODE", "Java stub generated"));

        String template = templates.load();
        AiCompletion adrCompletion = aiGateway.completeMeasured(new AiCall(
                "factory", "FACTORY_ADR", actor, item.id(), FactoryPrompts.adr(item, plan, template), false, pinned, "FACTORY"));
        metrics = metrics.plus(adrCompletion);
        String adr = clip(FactoryPipeline.ADR_BANNER + JsonPayloads.stripFence(adrCompletion.content()));
        onStep.accept(FactoryModels.StepView.ok("GENERATE_ADR", "ADR draft generated"));

        ReviewModels.MeasuredReview measured = reviews.createMeasured(adr, actor, pinned);
        metrics = metrics.plus(measured.metrics());
        onStep.accept(FactoryModels.StepView.ok(
                "REVIEW_ADR",
                "ADR review " + measured.view().id() + " score " + measured.view().overallScore()));

        onStep.accept(FactoryModels.StepView.ok(
                "RECORD_METRICS",
                "latencyMs=" + metrics.latencyMs()
                        + " totalTokens=" + metrics.totalTokens()
                        + " tokensEstimated=" + metrics.tokensEstimated()
                        + " adrScore=" + measured.view().overallScore()
                        + " schemaValid=" + measured.schemaValid()));

        String branch = "archfactory/" + item.id().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, String> files = new LinkedHashMap<>();
        files.put("src/main/java/com/archfactory/generated/GeneratedStub.java", code);
        files.put("docs/adr/" + item.id().toLowerCase(Locale.ROOT) + "-draft.md", adr);
        DraftMergeRequest mergeRequest = gitLab.openDraft(new OpenDraftRequest(
                branch,
                "Draft: " + item.title(),
                "ArchFactory simulated draft. Do not merge.",
                files));
        if (mergeRequest.merged() || !mergeRequest.draft()) {
            throw new IllegalStateException("Refusing a merge request that is not an unmerged draft");
        }
        auditSink.append(AuditCommand.of(
                "factory", "FACTORY_OPEN_DRAFT_MR", actor, item.id(), metrics.modelName(),
                branch, mergeRequest.url(), "SUCCESS"));
        onStep.accept(FactoryModels.StepView.ok("OPEN_DRAFT_MR", mergeRequest.label() + " " + mergeRequest.url()));
        return new Outcome(plan, code, adr, mergeRequest, measured, metrics, DecisionStatus.PENDING_APPROVAL);
    }

    public WorkItem load(String workItemId, String actor) {
        try {
            return ado.getWorkItem(workItemId);
        } catch (RuntimeException ex) {
            auditSink.append(AuditCommand.of(
                    "factory", "FACTORY_FETCH_WORK_ITEM", actor, workItemId, null,
                    workItemId, ex.getClass().getSimpleName(), "FAILED"));
            throw ex;
        }
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 60000 ? value : value.substring(0, 60000);
    }

    public record Outcome(
            String plan,
            String codeStub,
            String adrDraft,
            DraftMergeRequest mergeRequest,
            ReviewModels.MeasuredReview review,
            RunMetrics metrics,
            DecisionStatus status
    ) {
    }
}
