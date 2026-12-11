package com.archfactory.factory;

import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.audit.AuditSink;
import com.archfactory.common.DecisionStatus;
import com.archfactory.config.ArchFactoryProperties;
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
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FactoryAutomationServiceTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void automatedRunPausesForApprovalAndRecordsItselfOnTheBenchmarkBoard() {
        FakeAiGateway fake = scripted();
        InMemoryAuditSink audit = new InMemoryAuditSink();
        AtomicReference<FactoryBenchmarkSample> recorded = new AtomicReference<>();
        FactoryService service = service(fake, audit, recorded::set);
        FactoryModels.FactoryRunView view = service.startAutomated("WI-1042", "demo.architect", null);
        assertThat(view.status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(view.automated()).isTrue();
        assertThat(view.linkedReviewId()).isNotNull();
        assertThat(view.adrScore()).isEqualTo(2.4);
        assertThat(view.schemaValid()).isTrue();
        assertThat(view.mrUrl()).contains("SIMULATED-");
        assertThat(view.steps()).extracting(FactoryModels.StepView::name).contains("REVIEW_ADR", "RECORD_METRICS", "OPEN_DRAFT_MR");
        assertThat(recorded.get().overallScore()).isEqualTo(2.4);
        assertThat(audit.events()).extracting(event -> event.actionType()).contains("FACTORY_AUTOMATED_COMPLETE");
        assertThat(audit.events()).allSatisfy(event -> assertThat(event.toString()).doesNotContain("Add a cache"));
    }

    @Test
    void webhookIsHiddenUntilEnabledAndRejectsAMissingSecret() {
        ArchFactoryProperties properties = new ArchFactoryProperties();
        InMemoryAuditSink audit = new InMemoryAuditSink();
        WebhookGate gate = new WebhookGate(properties, audit);
        FactoryService factory = mock(FactoryService.class);
        FactoryController controller = new FactoryController(
                factory,
                new MockAdoWorkItemClient(),
                new SimulatedGitLabClient(),
                new com.archfactory.web.DemoActorResolver(properties),
                gate);
        assertThat(controller.webhook(new FactoryController.WorkItemWebhook("WI-1042", null, null, null, null, null), null, null).getStatusCode().value())
                .isEqualTo(404);
        verify(factory, never()).startAutomated(any(WorkItem.class), any(), any(), any());

        properties.getWebhooks().setEnabled(true);
        assertThatThrownBy(() -> controller.webhook(
                new FactoryController.WorkItemWebhook("WI-1042", null, null, null, null, "delivery-1"),
                "",
                "delivery-1"))
                .isInstanceOf(ArchFactoryException.class);
        assertThat(audit.events()).extracting(event -> event.actionType()).contains("FACTORY_WEBHOOK_REJECTED");

        properties.getWebhooks().setSecret("local-demo-secret");
        when(factory.startAutomated(any(WorkItem.class), any(), any(), any())).thenReturn(mock(FactoryModels.FactoryRunView.class));
        controller.webhook(
                new FactoryController.WorkItemWebhook("WI-1042", null, null, null, null, "delivery-1"),
                "local-demo-secret",
                "delivery-1");
        verify(factory).startAutomated(any(WorkItem.class), org.mockito.ArgumentMatchers.eq("webhook"), any(), org.mockito.ArgumentMatchers.eq("delivery-1"));
    }

    private FactoryService service(FakeAiGateway fake, InMemoryAuditSink audit, FactoryBenchmarkSink sink) {
        ArchFactoryProperties properties = new ArchFactoryProperties();
        properties.getAi().setModel("fake-model");
        AdrReviewRepository reviews = mock(AdrReviewRepository.class);
        AdrEmbeddingRepository embeddings = mock(AdrEmbeddingRepository.class);
        when(reviews.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(embeddings.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ReviewService reviewService = new ReviewService(
                new ChecklistLoader(mapper),
                new ReviewResponseValidator(mapper),
                new AuditingAiGateway(fake, audit, "fake-model"),
                reviews,
                embeddings,
                audit,
                properties,
                mapper);
        Map<UUID, FactoryRun> store = new HashMap<>();
        FactoryRunRepository runs = mock(FactoryRunRepository.class);
        when(runs.save(any())).thenAnswer(invocation -> {
            FactoryRun run = invocation.getArgument(0);
            store.put(run.getId(), run);
            return run;
        });
        when(runs.findById(any())).thenAnswer(invocation -> Optional.ofNullable(store.get(invocation.getArgument(0))));
        when(runs.findByWebhookDeliveryId(any())).thenReturn(Optional.empty());
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        AuditingAiGateway gateway = new AuditingAiGateway(fake, audit, "fake-model");
        return new FactoryService(
                new MockAdoWorkItemClient(),
                new FactoryPipeline(new MockAdoWorkItemClient(), gateway, new SimulatedGitLabClient(), audit, new AdrTemplateLoader()),
                new AutomatedFactoryPipeline(
                        new MockAdoWorkItemClient(),
                        gateway,
                        new SimulatedGitLabClient(),
                        audit,
                        new AdrTemplateLoader(),
                        reviewService),
                runs,
                reviewService,
                audit,
                properties,
                mapper,
                new TransactionTemplate(manager),
                Runnable::run,
                sink);
    }

    private static FakeAiGateway scripted() {
        return new FakeAiGateway()
                .respond("## Plan\nAdd a cache.")
                .respond("package com.archfactory.generated;\npublic class GeneratedStub {}")
                .respond("# ADR\n\n## Security\nMissing.")
                .respond(AutomatedFactoryPipelineTest.validReview());
    }
}
