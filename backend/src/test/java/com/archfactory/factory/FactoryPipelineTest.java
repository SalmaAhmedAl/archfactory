package com.archfactory.factory;

import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.common.DecisionStatus;
import com.archfactory.integration.ado.MockAdoWorkItemClient;
import com.archfactory.integration.ado.WorkItemNotFoundException;
import com.archfactory.integration.gitlab.SimulatedGitLabClient;
import com.archfactory.testsupport.FakeAiGateway;
import com.archfactory.testsupport.InMemoryAuditSink;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FactoryPipelineTest {

    @Test
    void runsTheLoopToASimulatedDraftAndAuditsEveryStep() {
        FakeAiGateway fake = new FakeAiGateway()
                .respond("## Plan\nAdd a cache in front of the ledger read.")
                .respond("package com.archfactory.generated;\npublic class GeneratedStub {}")
                .respond("# ADR-1042\n\n## Security\nMissing.\n\n## Non-functional requirements\nMissing.");
        InMemoryAuditSink audit = new InMemoryAuditSink();
        SimulatedGitLabClient gitLab = new SimulatedGitLabClient();
        FactoryPipeline pipeline = new FactoryPipeline(
                new MockAdoWorkItemClient(),
                new AuditingAiGateway(fake, audit, "fake-model"),
                gitLab,
                audit,
                new AdrTemplateLoader());
        List<FactoryModels.StepView> steps = new ArrayList<>();

        FactoryModels.FactoryResult result = pipeline.run("WI-1042", "demo.architect", steps::add);

        assertThat(result.status()).isEqualTo(DecisionStatus.PENDING_APPROVAL);
        assertThat(result.plan()).contains("Plan");
        assertThat(result.codeStub()).contains("TODO(real-integration)").contains("GeneratedStub");
        assertThat(result.adrDraft()).contains("DRAFT").contains("Security");
        assertThat(result.mergeRequest().url()).contains("SIMULATED-");
        assertThat(result.mergeRequest().url()).contains("gitlab.example.invalid");
        assertThat(result.mergeRequest().draft()).isTrue();
        assertThat(result.mergeRequest().merged()).isFalse();
        assertThat(result.mergeRequest().label()).contains("SIMULATED");
        assertThat(steps).extracting(FactoryModels.StepView::name).containsExactly(
                "FETCH_WORK_ITEM", "GENERATE_PLAN", "GENERATE_CODE", "GENERATE_ADR", "OPEN_DRAFT_MR");
        assertThat(steps).allSatisfy(step -> assertThat(step.status()).isEqualTo("SUCCEEDED"));
        assertThat(gitLab.recordedDrafts()).hasSize(1);
        assertThat(audit.events()).extracting(event -> event.actionType()).contains(
                "FACTORY_FETCH_WORK_ITEM", "FACTORY_PLAN", "FACTORY_CODE", "FACTORY_ADR", "FACTORY_OPEN_DRAFT_MR");
        assertThat(audit.events()).allSatisfy(event -> {
            assertThat(event.inputSha256()).hasSize(64);
            assertThat(event.toString()).doesNotContain("Add a cache");
        });
    }

    @Test
    void unknownWorkItemIsAuditedAndNotSentToTheModel() {
        FakeAiGateway fake = new FakeAiGateway();
        InMemoryAuditSink audit = new InMemoryAuditSink();
        FactoryPipeline pipeline = new FactoryPipeline(
                new MockAdoWorkItemClient(),
                new AuditingAiGateway(fake, audit, "fake-model"),
                new SimulatedGitLabClient(),
                audit,
                new AdrTemplateLoader());

        assertThatThrownBy(() -> pipeline.run("WI-404", "demo.architect", step -> { }))
                .isInstanceOf(WorkItemNotFoundException.class);
        assertThat(fake.calls()).isEmpty();
        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.actionType()).isEqualTo("FACTORY_FETCH_WORK_ITEM");
            assertThat(event.status()).isEqualTo("FAILED");
        });
    }
}
