package com.archfactory.review;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiCompletion;
import com.archfactory.ai.AiGateway;
import com.archfactory.factory.RunMetrics;
import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.audit.Sha256Hex;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReviewService {

    private final ChecklistLoader checklists;
    private final ReviewResponseValidator validator;
    private final AiGateway aiGateway;
    private final AdrReviewRepository reviews;
    private final AdrEmbeddingRepository embeddings;
    private final AuditSink auditSink;
    private final ArchFactoryProperties properties;
    private final ObjectMapper objectMapper;

    public ReviewService(
            ChecklistLoader checklists,
            ReviewResponseValidator validator,
            AiGateway aiGateway,
            AdrReviewRepository reviews,
            AdrEmbeddingRepository embeddings,
            AuditSink auditSink,
            ArchFactoryProperties properties,
            ObjectMapper objectMapper
    ) {
        this.checklists = checklists;
        this.validator = validator;
        this.aiGateway = aiGateway;
        this.reviews = reviews;
        this.embeddings = embeddings;
        this.auditSink = auditSink;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public ReviewModels.ReviewView create(String markdown, String actor) {
        return create(markdown, actor, null);
    }

    public ReviewModels.ReviewView create(String markdown, String actor, String modelId) {
        return createMeasured(markdown, actor, modelId).view();
    }

    public ReviewModels.MeasuredReview createMeasured(String markdown, String actor, String modelId) {
        Scored scored = score(markdown, actor, modelId);
        ReviewModels.ReviewScore score = scored.outcome().score();
        String resultJson = write(score);
        String model = modelName(scored.metrics());
        AdrReview review = reviews.save(AdrReview.pending(
                ReviewModels.titleFrom(scored.body()),
                scored.body(),
                scored.checklist().id(),
                score.overallScore(),
                resultJson,
                model,
                actor));
        embeddings.save(AdrEmbedding.placeholder(review.getId(), Sha256Hex.ofNullable(scored.body())));
        auditSink.append(AuditCommand.of(
                "review",
                "REVIEW_PERSISTED",
                actor,
                review.getId().toString(),
                model,
                scored.body(),
                resultJson,
                "SUCCESS"));
        return new ReviewModels.MeasuredReview(ReviewModels.ReviewView.from(review, score), scored.metrics(), true, 0);
    }

    public ReviewModels.MeasuredReview scoreReadonly(String markdown, String actor, String modelId) {
        Scored scored = score(markdown, actor, modelId);
        String resultJson = write(scored.outcome().score());
        auditSink.append(AuditCommand.of(
                "review",
                "REVIEW_SCORE_READONLY",
                actor,
                null,
                modelName(scored.metrics()),
                Integer.toString(scored.body().length()),
                resultJson,
                "SUCCESS"));
        ReviewModels.ReviewView view = new ReviewModels.ReviewView(
                null,
                ReviewModels.titleFrom(scored.body()),
                null,
                scored.outcome().score().overallScore(),
                scored.outcome().score().summary(),
                scored.outcome().score().items(),
                modelName(scored.metrics()),
                scored.checklist().id(),
                actor,
                null,
                null);
        return new ReviewModels.MeasuredReview(view, scored.metrics(), true, 0);
    }

    private Scored score(String markdown, String actor, String modelId) {
        String body = markdown == null ? "" : markdown.trim();
        if (body.isEmpty()) {
            throw ArchFactoryException.badRequest("markdown is required");
        }
        ChecklistDocument checklist = checklists.load();
        String prompt = ReviewPrompts.initial(checklist, body);
        ReviewResponseValidator.Outcome outcome = null;
        String lastRaw = "";
        RunMetrics metrics = RunMetrics.empty();
        for (int attempt = 0; attempt < 2; attempt++) {
            String action = attempt == 0 ? "REVIEW_SCORE" : "REVIEW_SCORE_RETRY";
            AiCompletion completion = aiGateway.completeMeasured(new AiCall(
                    "review", action, actor, null, prompt, true, modelId, "ADR_REVIEW"));
            metrics = metrics.plus(completion);
            lastRaw = completion.content();
            outcome = validator.parse(lastRaw, checklist);
            if (outcome.ok()) {
                break;
            }
            prompt = ReviewPrompts.repair(checklist, body, lastRaw, outcome.errorText());
        }
        if (outcome == null || !outcome.ok()) {
            String errors = outcome == null ? "empty model response" : outcome.errorText();
            throw ArchFactoryException.badGateway("The local model did not return a valid review. " + errors);
        }
        return new Scored(body, checklist, outcome, metrics);
    }

    private String modelName(RunMetrics metrics) {
        if (metrics != null && metrics.modelName() != null && !metrics.modelName().isBlank()
                && !"unspecified".equals(metrics.modelName())) {
            return metrics.modelName();
        }
        return properties.getAi().getModel();
    }

    public List<ReviewModels.ReviewView> list() {
        return reviews.findAllByOrderByCreatedAtDesc().stream().map(this::toView).toList();
    }

    public ReviewModels.ReviewView get(java.util.UUID id) {
        return toView(reviews.findById(id).orElseThrow(() -> ArchFactoryException.notFound("Review not found")));
    }

    private ReviewModels.ReviewView toView(AdrReview review) {
        try {
            ReviewModels.ReviewScore score = ReviewModels.parseStored(objectMapper.readTree(review.getResultJson()));
            return ReviewModels.ReviewView.from(review, score);
        } catch (Exception ex) {
            throw ArchFactoryException.badGateway("Stored review could not be read");
        }
    }

    private String write(ReviewModels.ReviewScore score) {
        try {
            return objectMapper.writeValueAsString(score);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not store review score", ex);
        }
    }

    private record Scored(
            String body,
            ChecklistDocument checklist,
            ReviewResponseValidator.Outcome outcome,
            RunMetrics metrics
    ) {
    }
}
