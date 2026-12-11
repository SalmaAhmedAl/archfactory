package com.archfactory.benchmark;

import com.archfactory.ai.AiGateway;
import com.archfactory.audit.AuditSink;
import com.archfactory.factory.AdrTemplateLoader;
import com.archfactory.factory.FactoryBenchmarkSample;
import com.archfactory.integration.ado.MockAdoWorkItemClient;
import com.archfactory.review.ChecklistLoader;
import com.archfactory.review.ReviewService;
import com.archfactory.testsupport.FakeAiGateway;
import com.archfactory.testsupport.InMemoryAuditSink;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BenchmarkServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void dryRunPersistsSideBySideMetricsWithoutCallingAModel() {
        FakeAiGateway fake = new FakeAiGateway();
        InMemoryAuditSink audit = new InMemoryAuditSink();
        List<BenchmarkResult> stored = new ArrayList<>();
        BenchmarkService service = service(fake, audit, stored);
        BenchmarkModels.RunView view = service.run(new BenchmarkModels.BenchmarkRequest(
                "ADR_REVIEW",
                List.of("ollama-a", "ollama-b"),
                true,
                null,
                null), "demo.architect");
        assertThat(fake.calls()).isEmpty();
        assertThat(view.dryRun()).isTrue();
        assertThat(view.results()).hasSize(2);
        assertThat(view.results()).allSatisfy(result -> {
            assertThat(result.schemaValid()).isTrue();
            assertThat(result.errorCount()).isZero();
            assertThat(result.latencyMs()).isPositive();
            assertThat(result.totalTokens()).isPositive();
            assertThat(result.tokensEstimated()).isFalse();
            assertThat(result.overallScore()).isBetween(0.0, 5.0);
            assertThat(result.criterionScoresJson()).contains("security");
        });
        assertThat(view.passRate()).isEqualTo(100.0);
        assertThat(stored).hasSize(2);
        assertThat(audit.events()).extracting(event -> event.actionType()).contains("BENCHMARK_RECORDED");
        assertThat(audit.events()).allSatisfy(event -> assertThat(event.inputSha256()).hasSize(64));
    }

    @Test
    void factorySubjectIsStoredOnTheSameBoard() {
        List<BenchmarkResult> stored = new ArrayList<>();
        BenchmarkService service = service(new FakeAiGateway(), new InMemoryAuditSink(), stored);
        service.record(new FactoryBenchmarkSample(
                UUID.randomUUID(),
                "demo.architect",
                "ollama-default",
                "llama3.1:8b",
                true,
                120,
                10,
                20,
                30,
                true,
                3.4,
                "[]",
                true,
                0,
                "auto",
                "selected from recent scores"));
        assertThat(stored).singleElement().satisfies(row -> {
            assertThat(row.getSubject()).isEqualTo("ArchFactory");
            assertThat(row.getProviderId()).isEqualTo("ollama-default");
            assertThat(row.getOverallScore()).isEqualTo(3.4);
            assertThat(row.getTaskType()).isEqualTo("ADR_REVIEW");
            assertThat(row.getRoutingRationale()).contains("recent scores");
        });
    }

    private BenchmarkService service(AiGateway gateway, AuditSink audit, List<BenchmarkResult> stored) {
        BenchmarkRunRepository runs = mock(BenchmarkRunRepository.class);
        BenchmarkResultRepository results = mock(BenchmarkResultRepository.class);
        when(runs.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(runs.findById(any())).thenReturn(Optional.empty());
        when(results.save(any())).thenAnswer(invocation -> {
            BenchmarkResult result = invocation.getArgument(0);
            stored.add(result);
            return result;
        });
        when(results.findByBenchmarkRunIdOrderByCreatedAtAsc(any())).thenAnswer(invocation -> List.copyOf(stored));
        return new BenchmarkService(
                runs,
                results,
                gateway,
                mock(ReviewService.class),
                new ChecklistLoader(mapper),
                new MockAdoWorkItemClient(),
                new AdrTemplateLoader(),
                audit,
                mapper);
    }
}
