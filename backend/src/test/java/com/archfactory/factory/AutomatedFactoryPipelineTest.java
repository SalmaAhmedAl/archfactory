package com.archfactory.factory;

import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.common.DecisionStatus;
import com.archfactory.integration.ado.MockAdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.SimulatedGitLabClient;
import com.archfactory.review.AdrEmbeddingRepository;
import com.archfactory.review.AdrReviewRepository;
import com.archfactory.review.ChecklistLoader;
import com.archfactory.review.ReviewResponseValidator;
import com.archfactory.review.ReviewService;
import com.archfactory.testsupport.FakeAiGateway;
import com.archfactory.testsupport.InMemoryAuditSink;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutomatedFactoryPipelineTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void runsReviewMetricsAndDraftThenStopsPending() {
        FakeAiGateway fake = new FakeAiGateway()
                .respond("## Plan\nAdd a cache.")
                .respond("package com.archfactory.generated;\npublic class GeneratedStub {}")
                .respond("# ADR-1042\n\n## Security\nMissing.\n\n## Non-functional requirements\nMissing.")
                .respond(validReview());
        InMemoryAuditSink audit = new InMemoryAuditSink();
        SimulatedGitLabClient gitLab = new SimulatedGitLabClient();
        ReviewService reviews = reviewService(fake, audit);
        AutomatedFactoryPipeline pipeline = new AutomatedFactoryPipeline(
                new MockAdoWorkItemClient(),
                new AuditingAiGateway(fake, audit, "fake-model"),
                gitLab,
                audit,
                new AdrTemplateLoader(),
                reviews);
        WorkItem item = new MockAdoWorkItemClient().getWorkItem("WI-1042");
        List<FactoryModels.StepView> steps = new ArrayList<>();

        AutomatedFactoryPipeline.Outcome outcome = pipeline.run(item, "demo.architect", null, steps::add);

        assertThat(outcome.status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(outcome.codeStub()).contains("TODO(real-integration)").contains("GeneratedStub");
        assertThat(outcome.adrDraft()).contains("DRAFT");
        assertThat(outcome.review().view().status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(outcome.review().view().overallScore()).isEqualTo(2.4);
        assertThat(outcome.review().schemaValid()).isTrue();
        assertThat(outcome.mergeRequest().draft()).isTrue();
        assertThat(outcome.mergeRequest().merged()).isFalse();
        assertThat(outcome.mergeRequest().url()).contains("SIMULATED-");
        assertThat(outcome.metrics().latencyMs()).isGreaterThanOrEqualTo(0);
        assertThat(outcome.metrics().totalTokens()).isPositive();
        assertThat(steps).extracting(FactoryModels.StepView::name).containsExactly(
                "FETCH_WORK_ITEM",
                "GENERATE_PLAN",
                "GENERATE_CODE",
                "GENERATE_ADR",
                "REVIEW_ADR",
                "RECORD_METRICS",
                "OPEN_DRAFT_MR");
        assertThat(audit.events()).extracting(event -> event.actionType()).contains(
                "FACTORY_FETCH_WORK_ITEM", "FACTORY_PLAN", "REVIEW_SCORE", "REVIEW_PERSISTED", "FACTORY_OPEN_DRAFT_MR");
        assertThat(audit.events()).allSatisfy(event -> {
            assertThat(event.inputSha256()).hasSize(64);
            assertThat(event.toString()).doesNotContain("Add a cache");
        });
        assertThat(gitLab.recordedDrafts()).hasSize(1);
    }

    private ReviewService reviewService(FakeAiGateway fake, InMemoryAuditSink audit) {
        AdrReviewRepository reviews = mock(AdrReviewRepository.class);
        AdrEmbeddingRepository embeddings = mock(AdrEmbeddingRepository.class);
        when(reviews.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(embeddings.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        com.archfactory.config.ArchFactoryProperties properties = new com.archfactory.config.ArchFactoryProperties();
        properties.getAi().setModel("fake-model");
        return new ReviewService(
                new ChecklistLoader(mapper),
                new ReviewResponseValidator(mapper),
                new AuditingAiGateway(fake, audit, "fake-model"),
                reviews,
                embeddings,
                audit,
                properties,
                mapper);
    }

    static String validReview() {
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
