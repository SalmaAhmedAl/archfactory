package com.archfactory.genui;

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

class GenUiServiceTest {

    private FakeAiGateway fake;
    private InMemoryAuditSink audit;
    private UiSpecRepository repository;
    private GenUiService service;

    @BeforeEach
    void setUp() {
        fake = new FakeAiGateway();
        audit = new InMemoryAuditSink();
        repository = mock(UiSpecRepository.class);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ArchFactoryProperties properties = new ArchFactoryProperties();
        properties.getAi().setModel("fake-model");
        service = new GenUiService(
                new UiSpecValidator(new ObjectMapper()),
                new AuditingAiGateway(fake, audit, "fake-model"),
                repository,
                audit,
                properties,
                new ObjectMapper());
    }

    @Test
    void feedsValidationErrorsBackAndRetries() {
        fake.respond("""
                {"title":"Bad","layout":"stack","components":[{"id":"card","type":"kpiCard","title":"Open","props":{"label":"<script>alert(1)</script>"}}]}
                """);
        fake.respond(validSpec());

        GenUiModels.SpecView view = service.generate(
                "A dashboard of ADR review scores per team with a status filter and a table of pending board decisions",
                "demo.architect");

        assertThat(fake.calls()).hasSize(2);
        assertThat(fake.calls().get(1).prompt()).contains("plain text only");
        assertThat(view.status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(view.version()).isEqualTo(1);
        assertThat(view.spec().path("title").asText()).isEqualTo("ADR board");
        assertThat(audit.events()).extracting(event -> event.actionType())
                .contains("GENUI_SPEC", "GENUI_SPEC_RETRY", "GENUI_PERSISTED");
    }

    @Test
    void stopsAfterTwoRetries() {
        fake.respond("nope").respond("nope").respond("nope");

        assertThatThrownBy(() -> service.generate("A ledger screen", "demo.architect"))
                .isInstanceOf(com.archfactory.web.ArchFactoryException.class);
        assertThat(fake.calls()).hasSize(3);
        verify(repository, never()).save(any());
        assertThat(audit.events()).extracting(event -> event.actionType()).doesNotContain("GENUI_PERSISTED");
    }

    private static String validSpec() {
        return """
                {
                  "title": "ADR board",
                  "layout": "split",
                  "components": [
                    {"id": "openReviews", "type": "kpiCard", "title": "Open reviews", "props": {"label": "Open", "value": "12"}},
                    {"id": "decisions", "type": "table", "title": "Pending decisions", "bind": "reviewTable"}
                  ]
                }
                """;
    }
}
