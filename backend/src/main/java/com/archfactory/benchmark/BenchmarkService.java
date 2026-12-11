package com.archfactory.benchmark;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiCompletion;
import com.archfactory.ai.AiGateway;
import com.archfactory.ai.ProviderBlockedException;
import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.audit.Sha256Hex;
import com.archfactory.factory.AdrTemplateLoader;
import com.archfactory.factory.FactoryBenchmarkSample;
import com.archfactory.factory.FactoryBenchmarkSink;
import com.archfactory.factory.FactoryPrompts;
import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.review.ChecklistDocument;
import com.archfactory.review.ChecklistLoader;
import com.archfactory.review.ReviewModels;
import com.archfactory.review.ReviewService;
import com.archfactory.support.JsonPayloads;
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class BenchmarkService implements FactoryBenchmarkSink {

    private final BenchmarkRunRepository runs;
    private final BenchmarkResultRepository results;
    private final AiGateway aiGateway;
    private final ReviewService reviews;
    private final ChecklistLoader checklists;
    private final AdoWorkItemClient ado;
    private final AdrTemplateLoader templates;
    private final AuditSink auditSink;
    private final ObjectMapper objectMapper;

    public BenchmarkService(
            BenchmarkRunRepository runs,
            BenchmarkResultRepository results,
            AiGateway aiGateway,
            ReviewService reviews,
            ChecklistLoader checklists,
            AdoWorkItemClient ado,
            AdrTemplateLoader templates,
            AuditSink auditSink,
            ObjectMapper objectMapper
    ) {
        this.runs = runs;
        this.results = results;
        this.aiGateway = aiGateway;
        this.reviews = reviews;
        this.checklists = checklists;
        this.ado = ado;
        this.templates = templates;
        this.auditSink = auditSink;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BenchmarkModels.RunView run(BenchmarkModels.BenchmarkRequest request, String actor) {
        String task = normalizeTask(request.task());
        if (request.modelIds() == null || request.modelIds().size() < 2) {
            throw ArchFactoryException.badRequest("Select at least two models");
        }
        String fingerprint = task + "\n" + String.join(",", request.modelIds()) + "\n" + request.dryRun();
        BenchmarkRun run = runs.save(BenchmarkRun.start(
                task,
                request.dryRun(),
                false,
                null,
                Sha256Hex.ofNullable(fingerprint),
                actor));
        List<BenchmarkResult> stored = new ArrayList<>();
        for (String modelId : request.modelIds()) {
            BenchmarkResult result = request.dryRun()
                    ? dryResult(run, modelId.trim(), task)
                    : liveResult(run, modelId.trim(), task, request, actor);
            stored.add(results.save(result));
        }
        auditSink.append(AuditCommand.of(
                "benchmark",
                "BENCHMARK_RECORDED",
                actor,
                run.getId().toString(),
                null,
                fingerprint,
                summary(stored),
                "SUCCESS"));
        return toView(run, stored);
    }

    @Transactional(readOnly = true)
    public List<BenchmarkModels.RunView> list() {
        return runs.findAllByOrderByCreatedAtDesc().stream()
                .limit(50)
                .map(run -> toView(run, results.findByBenchmarkRunIdOrderByCreatedAtAsc(run.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public BenchmarkModels.RunView get(UUID id) {
        BenchmarkRun run = runs.findById(id).orElseThrow(() -> ArchFactoryException.notFound("Benchmark run not found"));
        return toView(run, results.findByBenchmarkRunIdOrderByCreatedAtAsc(id));
    }

    @Transactional(readOnly = true)
    public List<BenchmarkModels.TrendPoint> trend(String subject) {
        String name = subject == null || subject.isBlank() ? BenchmarkResult.SUBJECT_ARCHFACTORY : subject.trim();
        return results.findBySubjectOrderByCreatedAtAsc(name).stream()
                .filter(row -> row.getOverallScore() != null)
                .map(row -> new BenchmarkModels.TrendPoint(
                        row.getId(),
                        sourceOf(row.getBenchmarkRunId()),
                        row.getProviderId(),
                        row.getModelName(),
                        row.getOverallScore(),
                        row.getSchemaValid(),
                        row.getErrorCount(),
                        row.getLatencyMs(),
                        row.getTotalTokens(),
                        row.isTokensEstimated(),
                        row.getCreatedAt()))
                .toList();
    }

    @Override
    @Transactional
    public void record(FactoryBenchmarkSample sample) {
        boolean scored = sample.overallScore() != null;
        String task = scored ? "ADR_REVIEW" : "FACTORY";
        BenchmarkRun run = runs.save(BenchmarkRun.start(
                task,
                false,
                true,
                sample.factoryRunId(),
                Sha256Hex.ofNullable(sample.factoryRunId() == null ? "" : sample.factoryRunId().toString()),
                sample.actor()));
        BenchmarkResult result = results.save(BenchmarkResult.row(
                run.getId(),
                task,
                BenchmarkResult.SUBJECT_ARCHFACTORY,
                sample.providerId(),
                sample.modelName(),
                sample.localModel(),
                sample.latencyMs(),
                sample.promptTokens(),
                sample.completionTokens(),
                sample.totalTokens(),
                sample.tokensEstimated(),
                sample.overallScore(),
                sample.criterionScoresJson(),
                sample.schemaValid(),
                sample.errorCount(),
                true,
                sample.routingMode(),
                sample.routingRationale()));
        auditSink.append(AuditCommand.of(
                "benchmark",
                "BENCHMARK_RECORDED",
                sample.actor(),
                run.getId().toString(),
                sample.modelName(),
                "ArchFactory\n" + task + "\n" + sample.factoryRunId(),
                summary(List.of(result)),
                "SUCCESS"));
    }

    private BenchmarkResult dryResult(BenchmarkRun run, String modelId, String task) {
        ChecklistDocument checklist = checklists.load();
        int shift = Math.floorMod(modelId.hashCode(), 3);
        List<ReviewModels.ItemScore> items = new ArrayList<>();
        int index = 0;
        int sum = 0;
        for (ChecklistDocument.ChecklistItem item : checklist.items()) {
            int score = Math.min(5, 2 + ((shift + index) % 3));
            sum += score;
            items.add(new ReviewModels.ItemScore(item.id(), item.title(), score, "Dry-run fixture for " + modelId));
            index++;
        }
        double overall = checklist.items().isEmpty() ? 0 : Math.round((sum * 100.0) / checklist.items().size()) / 100.0;
        int latency = 25 + modelId.length() * 3;
        int tokens = 120 + modelId.length() * 4;
        return BenchmarkResult.row(
                run.getId(),
                task,
                modelId,
                modelId,
                modelId,
                true,
                latency,
                tokens / 2,
                tokens / 2,
                tokens,
                false,
                overall,
                writeItems(items),
                true,
                0,
                true,
                "dry-run",
                "Deterministic dry-run. No model was called.");
    }

    private BenchmarkResult liveResult(
            BenchmarkRun run,
            String modelId,
            String task,
            BenchmarkModels.BenchmarkRequest request,
            String actor
    ) {
        long started = System.nanoTime();
        try {
            if ("FACTORY".equals(task)) {
                String workItemId = request.workItemId() == null || request.workItemId().isBlank()
                        ? "WI-1042"
                        : request.workItemId();
                WorkItem item = ado.getWorkItem(workItemId);
                AiCompletion draft = aiGateway.completeMeasured(new AiCall(
                        "benchmark",
                        "BENCHMARK_FACTORY_ADR",
                        actor,
                        run.getId().toString(),
                        FactoryPrompts.adr(item, "Benchmark plan for " + item.id(), templates.load()),
                        false,
                        modelId,
                        "FACTORY"));
                ReviewModels.MeasuredReview review = reviews.scoreReadonly(
                        JsonPayloads.stripFence(draft.content()), actor, draft.providerId());
                long latency = Math.max(0, (System.nanoTime() - started) / 1_000_000L) + review.metrics().latencyMs();
                return fromReview(run, task, modelId, draft, review, latency);
            }
            String markdown = request.markdown() == null || request.markdown().isBlank()
                    ? "# ADR\n\nBenchmark subject.\n"
                    : request.markdown();
            ReviewModels.MeasuredReview review = reviews.scoreReadonly(markdown, actor, modelId);
            return fromReview(run, task, modelId, null, review, review.metrics().latencyMs());
        } catch (ProviderBlockedException ex) {
            return failure(run, task, modelId, ex.getMessage());
        } catch (RuntimeException ex) {
            return failure(run, task, modelId, ex.getClass().getSimpleName());
        }
    }

    private BenchmarkResult fromReview(
            BenchmarkRun run,
            String task,
            String requestedModel,
            AiCompletion draft,
            ReviewModels.MeasuredReview review,
            long latency
    ) {
        String provider = draft != null && draft.providerId() != null ? draft.providerId() : review.metrics().providerId();
        if (provider == null || provider.isBlank()) {
            provider = requestedModel;
        }
        String model = review.view().modelName() == null ? requestedModel : review.view().modelName();
        int prompt = review.metrics().promptTokens() + (draft == null ? 0 : draft.promptTokens());
        int completion = review.metrics().completionTokens() + (draft == null ? 0 : draft.completionTokens());
        int total = review.metrics().totalTokens() + (draft == null ? 0 : draft.totalTokens());
        return BenchmarkResult.row(
                run.getId(),
                task,
                requestedModel,
                provider,
                model,
                draft == null ? review.metrics().local() : draft.local(),
                latency,
                prompt,
                completion,
                total,
                review.metrics().tokensEstimated() || (draft != null && draft.tokensEstimated()),
                review.view().overallScore(),
                writeItems(review.view().items()),
                review.schemaValid(),
                review.errorCount(),
                true,
                review.metrics().routingMode(),
                review.metrics().routingRationale());
    }

    private BenchmarkResult failure(BenchmarkRun run, String task, String modelId, String reason) {
        return BenchmarkResult.row(
                run.getId(),
                task,
                modelId,
                modelId,
                modelId,
                false,
                0,
                0,
                0,
                0,
                true,
                null,
                null,
                false,
                1,
                false,
                "explicit",
                clipReason(reason));
    }

    private BenchmarkModels.RunView toView(BenchmarkRun run, List<BenchmarkResult> rows) {
        List<BenchmarkModels.ResultView> views = rows.stream().map(BenchmarkModels.ResultView::from).toList();
        long considered = views.size();
        long passed = views.stream().filter(row -> Boolean.TRUE.equals(row.schemaValid()) && row.errorCount() == 0 && row.finished()).count();
        double passRate = considered == 0 ? 0 : Math.round((passed * 1000.0) / considered) / 10.0;
        return new BenchmarkModels.RunView(
                run.getId(),
                run.getTaskType(),
                run.isDryRun(),
                run.isSelfBenchmark(),
                run.getStatus(),
                run.getSourceFactoryRunId(),
                run.getCreatedBy(),
                run.getCreatedAt(),
                views,
                passRate);
    }

    private UUID sourceOf(UUID benchmarkRunId) {
        return runs.findById(benchmarkRunId).map(BenchmarkRun::getSourceFactoryRunId).orElse(null);
    }

    private String writeItems(List<ReviewModels.ItemScore> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private static String summary(List<BenchmarkResult> rows) {
        StringBuilder builder = new StringBuilder();
        for (BenchmarkResult row : rows) {
            builder.append(row.getSubject())
                    .append(" score=").append(row.getOverallScore())
                    .append(" latencyMs=").append(row.getLatencyMs())
                    .append(" tokens=").append(row.getTotalTokens())
                    .append(" schemaValid=").append(row.getSchemaValid())
                    .append('\n');
        }
        return builder.toString();
    }

    private static String normalizeTask(String task) {
        if (task == null) {
            throw ArchFactoryException.badRequest("task is required");
        }
        String value = task.trim().toUpperCase(Locale.ROOT);
        if (!"FACTORY".equals(value) && !"ADR_REVIEW".equals(value)) {
            throw ArchFactoryException.badRequest("task must be FACTORY or ADR_REVIEW");
        }
        return value;
    }

    private static String clipReason(String reason) {
        if (reason == null) {
            return "failed";
        }
        return reason.length() <= 400 ? reason : reason.substring(0, 400);
    }
}
