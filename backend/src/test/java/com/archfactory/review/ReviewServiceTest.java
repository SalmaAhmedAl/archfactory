package com.archfactory.review;

import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.common.DecisionStatus;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.testsupport.FakeAiGateway;
import com.archfactory.testsupport.InMemoryAuditSink;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private FakeAiGateway fake;
    private InMemoryAuditSink audit;
    private AdrReviewRepository reviews;
    private AdrEmbeddingRepository embeddings;
    private ReviewService service;

    @BeforeEach
    void setUp() {
        fake = new FakeAiGateway();
        audit = new InMemoryAuditSink();
        reviews = mock(AdrReviewRepository.class);
        embeddings = mock(AdrEmbeddingRepository.class);
        when(reviews.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(embeddings.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ArchFactoryProperties properties = new ArchFactoryProperties();
        properties.getAi().setModel("fake-model");
        service = new ReviewService(
                new ChecklistLoader(mapper),
                new ReviewResponseValidator(mapper),
                new AuditingAiGateway(fake, audit, "fake-model"),
                reviews,
                embeddings,
                audit,
                properties,
                mapper);
    }

    @Test
    void retriesOnceThenPersistsAPendingReview() {
        fake.respond("this is not json");
        fake.respond(validJson());

        ReviewModels.ReviewView view = service.create("# ADR-9 Cache\n\nA synthetic ADR.", "demo.architect");

        assertThat(fake.calls()).hasSize(2);
        assertThat(fake.calls().get(1).action()).isEqualTo("REVIEW_SCORE_RETRY");
        assertThat(fake.calls().get(1).prompt()).contains("not a JSON object");
        assertThat(view.status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(view.overallScore()).isEqualTo(2.4);
        assertThat(view.items()).hasSize(5);
        assertThat(view.modelName()).isEqualTo("fake-model");
        assertThat(audit.events()).extracting(event -> event.actionType())
                .contains("REVIEW_SCORE", "REVIEW_SCORE_RETRY", "REVIEW_PERSISTED");
        assertThat(audit.events()).allSatisfy(event -> {
            assertThat(event.inputSha256()).hasSize(64);
            assertThat(event.toString()).doesNotContain("this is not json");
        });
    }

    @Test
    void doesNotPersistWhenBothAttemptsAreMalformed() {
        fake.respond("nope");
        fake.respond("still nope");

        assertThatThrownBy(() -> service.create("# ADR\n\ntext", "demo.architect"))
                .isInstanceOf(com.archfactory.web.ArchFactoryException.class);
        verify(reviews, never()).save(any());
        assertThat(fake.calls()).hasSize(2);
    }

    private static String validJson() {
        return """
                {
                  "summary": "Context is usable. Security and non-functional requirements are thin.",
                  "overallScore": 2.4,
                  "items": [
                    {"itemId": "context", "score": 4, "comment": "Problem and constraints are stated."},
                    {"itemId": "alternatives", "score": 3, "comment": "Three options are named with reasons."},
                    {"itemId": "tradeoffs", "score": 3, "comment": "Staleness is weighed against ledger load."},
                    {"itemId": "security", "score": 1, "comment": "Security is deferred and tenant isolation is missing."},
                    {"itemId": "nfrs", "score": 1, "comment": "No numeric latency or freshness target."}
                  ]
                }
                """;
    }
}
