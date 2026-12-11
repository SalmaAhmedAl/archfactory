package com.archfactory.ai;

import com.archfactory.testsupport.InMemoryAuditSink;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoutingAiGatewayTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void blocksUnapprovedExternalProviderBeforeAnyHttpCall() {
        AtomicInteger calls = new AtomicInteger();
        ExternalHttpTransport transport = (url, token, body) -> {
            calls.incrementAndGet();
            return "{}";
        };
        InMemoryAuditSink audit = new InMemoryAuditSink();
        RoutingAiGateway router = router(false, "default", transport, ModelScoreHistory.empty(), audit);

        assertThatThrownBy(() -> router.completeMeasured(new AiCall(
                "review", "REVIEW_SCORE", "demo.architect", "adr", "secret prompt text", true, "remote", "ADR_REVIEW")))
                .isInstanceOf(ProviderBlockedException.class)
                .hasMessageContaining("not approved")
                .hasMessageNotContaining("secret prompt text");
        assertThat(calls).hasValue(0);
        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.actionType()).isEqualTo("AI_PROVIDER_BLOCKED");
            assertThat(event.status()).isEqualTo("FAILED");
            assertThat(event.inputSha256()).hasSize(64);
            assertThat(event.toString()).doesNotContain("secret prompt text");
        });
    }

    @Test
    void approvedExternalStillRequiresTheGlobalFlag() {
        AtomicInteger calls = new AtomicInteger();
        RoutingAiGateway router = router(false, "default", (url, token, body) -> {
            calls.incrementAndGet();
            return "{}";
        }, ModelScoreHistory.empty(), new InMemoryAuditSink(), true);
        assertThatThrownBy(() -> router.completeMeasured(new AiCall(
                "review", "REVIEW_SCORE", "demo.architect", null, "prompt", true, "remote", "ADR_REVIEW")))
                .isInstanceOf(ProviderBlockedException.class);
        assertThat(calls).hasValue(0);
    }

    @Test
    void sendsToHttpOnlyWhenBothApprovalFlagsAreOn() {
        AtomicInteger calls = new AtomicInteger();
        ExternalHttpTransport transport = (url, token, body) -> {
            calls.incrementAndGet();
            assertThat(url).isEqualTo("http://127.0.0.1:9/chat/completions");
            assertThat(token).isEqualTo("test-key");
            assertThat(body).contains("remote-model");
            return """
                    {"choices":[{"message":{"content":"ok"}}],"usage":{"prompt_tokens":3,"completion_tokens":1,"total_tokens":4}}
                    """;
        };
        InMemoryAuditSink audit = new InMemoryAuditSink();
        RoutingAiGateway router = router(true, "default", transport, ModelScoreHistory.empty(), audit, true);
        AiCompletion completion = router.completeMeasured(new AiCall(
                "review", "REVIEW_SCORE", "demo.architect", null, "prompt", true, "remote", "ADR_REVIEW"));
        assertThat(calls).hasValue(1);
        assertThat(completion.content()).isEqualTo("ok");
        assertThat(completion.providerId()).isEqualTo("remote");
        assertThat(completion.tokensEstimated()).isFalse();
        assertThat(completion.totalTokens()).isEqualTo(4);
        assertThat(audit.events()).extracting(event -> event.actionType()).contains("AI_ROUTE_SELECTED");
    }

    @Test
    void autoSelectsTheHigherScoringApprovedModel() {
        ModelScoreHistory history = (task, limit) -> List.of(
                new ModelScoreSample("slow", "slow-model", 2.0, true, 0, 80),
                new ModelScoreSample("fast", "fast-model", 4.5, true, 0, 40),
                new ModelScoreSample("remote", "remote-model", 5.0, true, 0, 10));
        RoutingAiGateway router = router(false, "auto", (url, token, body) -> "{}", history, new InMemoryAuditSink());
        RoutingDecision decision = router.preview("auto", "ADR_REVIEW");
        assertThat(decision.providerId()).isEqualTo("fast");
        assertThat(decision.mode()).isEqualTo("auto");
        assertThat(decision.rationale()).contains("fast").contains("avg=");
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void autoFallsBackToTheDefaultLocalModelWhenHistoryIsEmpty() {
        RoutingAiGateway router = router(false, "auto", (url, token, body) -> "{}", ModelScoreHistory.empty(), new InMemoryAuditSink());
        RoutingDecision decision = router.preview("auto", "FACTORY");
        assertThat(decision.providerId()).isEqualTo("local");
        assertThat(decision.rationale()).contains("Fell back");
    }

    private RoutingAiGateway router(
            boolean allowExternal,
            String mode,
            ExternalHttpTransport transport,
            ModelScoreHistory history,
            InMemoryAuditSink audit
    ) {
        return router(allowExternal, mode, transport, history, audit, false);
    }

    private RoutingAiGateway router(
            boolean allowExternal,
            String mode,
            ExternalHttpTransport transport,
            ModelScoreHistory history,
            InMemoryAuditSink audit,
            boolean remoteApproved
    ) {
        ConfiguredProvider local = new ConfiguredProvider("local", "ollama", "llama3.1:8b", "http://127.0.0.1:11434", "", true, true);
        ConfiguredProvider slow = new ConfiguredProvider("slow", "ollama", "slow-model", "http://127.0.0.1:11434", "", true, true);
        ConfiguredProvider fast = new ConfiguredProvider("fast", "ollama", "fast-model", "http://127.0.0.1:11434", "", true, true);
        ConfiguredProvider remote = new ConfiguredProvider(
                "remote", "compatible-http", "remote-model", "http://127.0.0.1:9", "test-key", false, remoteApproved);
        return new RoutingAiGateway(
                List.of(local, slow, fast, remote),
                local,
                allowExternal,
                mode,
                null,
                new CompatibleHttpGateway(transport, mapper),
                history,
                audit);
    }
}
