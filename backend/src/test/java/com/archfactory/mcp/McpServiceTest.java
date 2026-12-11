package com.archfactory.mcp;

import com.archfactory.benchmark.BenchmarkModels;
import com.archfactory.benchmark.BenchmarkService;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.review.AdrEmbeddingRepository;
import com.archfactory.review.AdrReviewRepository;
import com.archfactory.review.ChecklistLoader;
import com.archfactory.review.ReviewResponseValidator;
import com.archfactory.review.ReviewService;
import com.archfactory.testsupport.FakeAiGateway;
import com.archfactory.testsupport.InMemoryAuditSink;
import com.archfactory.web.DemoActorResolver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void disabledFlagReturnsNotFound() throws Exception {
        ArchFactoryProperties properties = new ArchFactoryProperties();
        McpController controller = new McpController(
                properties,
                new ChecklistLoader(mapper),
                mock(ReviewService.class),
                mock(BenchmarkService.class),
                mock(com.archfactory.benchmark.BenchmarkController.class),
                mapper,
                new DemoActorResolver(properties));
        JsonNode body = mapper.readTree("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertThat(controller.handle(body, new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void listsOnlyReadToolsAndRefusesWrites() throws Exception {
        AdrReviewRepository reviews = mock(AdrReviewRepository.class);
        AdrEmbeddingRepository embeddings = mock(AdrEmbeddingRepository.class);
        InMemoryAuditSink audit = new InMemoryAuditSink();
        ArchFactoryProperties properties = new ArchFactoryProperties();
        properties.getAi().setModel("fake-model");
        ReviewService reviewService = new ReviewService(
                new ChecklistLoader(mapper),
                new ReviewResponseValidator(mapper),
                new com.archfactory.ai.AuditingAiGateway(new FakeAiGateway().respond(reviewJson()), audit, "fake-model"),
                reviews,
                embeddings,
                audit,
                properties,
                mapper);
        BenchmarkService benchmarks = mock(BenchmarkService.class);
        when(benchmarks.list()).thenReturn(List.of());
        when(benchmarks.trend("ArchFactory")).thenReturn(List.of());
        McpService mcp = new McpService(
                new ChecklistLoader(mapper),
                reviewService,
                benchmarks,
                () -> new BenchmarkModels.RoutingView("default", "ollama-default", "llama3.1:8b", true, "local", "ollama-default", "llama3.1:8b", "fallback"),
                mapper);

        Map<String, Object> listed = mcp.handle(mapper.readTree("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"), "demo");
        assertThat(listed.get("result").toString()).contains("get_adr_checklist", "score_adr_readonly", "get_self_benchmark_trend", "get_routing_recommendation");
        assertThat(listed.get("result").toString()).doesNotContain("approve");

        Map<String, Object> refused = mcp.handle(mapper.readTree("""
                {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"approve","arguments":{}}}
                """), "demo");
        assertThat(refused.get("error").toString()).contains("read-only");
        verify(reviews, never()).save(org.mockito.ArgumentMatchers.any());

        Map<String, Object> scored = mcp.handle(mapper.readTree("""
                {"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"score_adr_readonly","arguments":{"markdown":"# ADR\\n\\nSecurity later."}}}
                """), "demo");
        assertThat(scored).containsKey("result");
        assertThat(scored.get("error")).isNull();
        verify(reviews, never()).save(org.mockito.ArgumentMatchers.any());
        verify(embeddings, never()).save(org.mockito.ArgumentMatchers.any());
        assertThat(audit.events()).extracting(event -> event.actionType()).contains("REVIEW_SCORE_READONLY");
    }

    private static String reviewJson() {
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
