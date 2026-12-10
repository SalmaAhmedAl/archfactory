package com.archfactory.review;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiGateway;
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
        String body = markdown == null ? "" : markdown.trim();
        if (body.isEmpty()) {
            throw ArchFactoryException.badRequest("markdown is required");
        }
        ChecklistDocument checklist = checklists.load();
        String prompt = ReviewPrompts.initial(checklist, body);
        ReviewResponseValidator.Outcome outcome = null;
        String lastRaw = "";
        for (int attempt = 0; attempt < 2; attempt++) {
            String action = attempt == 0 ? "REVIEW_SCORE" : "REVIEW_SCORE_RETRY";
            lastRaw = aiGateway.complete(new AiCall("review", action, actor, null, prompt, true));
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
        ReviewModels.ReviewScore score = outcome.score();
        String resultJson = write(score);
        AdrReview review = reviews.save(AdrReview.pending(
                ReviewModels.titleFrom(body),
                body,
                checklist.id(),
                score.overallScore(),
                resultJson,
                properties.getAi().getModel(),
                actor));
        embeddings.save(AdrEmbedding.placeholder(review.getId(), Sha256Hex.ofNullable(body)));
        auditSink.append(AuditCommand.of(
                "review",
                "REVIEW_PERSISTED",
                actor,
                review.getId().toString(),
                properties.getAi().getModel(),
                body,
                resultJson,
                "SUCCESS"));
        return ReviewModels.ReviewView.from(review, score);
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
}
