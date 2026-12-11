package com.archfactory.approval;

import com.archfactory.common.DecisionStatus;
import com.archfactory.factory.FactoryModels;
import com.archfactory.factory.FactoryRun;
import com.archfactory.factory.FactoryRunRepository;
import com.archfactory.factory.RunMetrics;
import com.archfactory.genui.UiSpecRepository;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.DraftMergeRequest;
import com.archfactory.review.AdrReview;
import com.archfactory.review.AdrReviewRepository;
import com.archfactory.testsupport.InMemoryAuditSink;
import com.archfactory.web.ArchFactoryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApprovalServiceTest {

    private AdrReviewRepository reviews;
    private FactoryRunRepository runs;
    private ApprovalRepository approvals;
    private InMemoryAuditSink audit;
    private ApprovalService service;

    @BeforeEach
    void setUp() {
        reviews = mock(AdrReviewRepository.class);
        runs = mock(FactoryRunRepository.class);
        approvals = mock(ApprovalRepository.class);
        audit = new InMemoryAuditSink();
        when(approvals.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service = new ApprovalService(reviews, mock(UiSpecRepository.class), runs, approvals, audit);
    }

    @Test
    void approveIsExplicitAndASecondDecisionConflicts() {
        AdrReview review = AdrReview.pending("Title", "# Title", "default-adr-checklist", 2.0, "{}", "fake-model", "demo.architect");
        when(reviews.findById(review.getId())).thenReturn(Optional.of(review));

        ApprovalModels.ApprovalView view = service.decide(
                ApprovalTargetType.REVIEW,
                review.getId(),
                new ApprovalModels.ApprovalRequest("approve", "Amina Hassan", "Security gap is visible."),
                "demo.architect");

        assertThat(view.resultingStatus()).isEqualTo("APPROVED");
        assertThat(view.decision()).isEqualTo("APPROVE");
        assertThat(review.getStatus()).isEqualTo(DecisionStatus.APPROVED);
        assertThat(view.note()).contains("Nothing is merged");
        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.actionType()).isEqualTo("APPROVAL_DECISION");
            assertThat(event.actor()).isEqualTo("Amina Hassan");
            assertThat(event.inputSha256()).hasSize(64);
            assertThat(event.toString()).doesNotContain("Security gap");
        });

        assertThatThrownBy(() -> service.decide(
                ApprovalTargetType.REVIEW,
                review.getId(),
                new ApprovalModels.ApprovalRequest("REJECT", "Amina Hassan", "too late"),
                "demo.architect"))
                .isInstanceOf(ArchFactoryException.class)
                .hasMessageContaining("cannot be finalized");
    }

    @Test
    void rejectFactoryRunDoesNotImplyMerge() {
        WorkItem item = new WorkItem("WI-1042", "Cache status", "Synthetic", List.of("a stub"));
        FactoryRun run = FactoryRun.running(item, "demo.architect", "fake-model");
        run.complete(new FactoryModels.FactoryResult(
                item,
                "plan",
                "code",
                "adr",
                new DraftMergeRequest(
                        "https://gitlab.example.invalid/sandbox/archfactory/-/merge_requests/SIMULATED-1",
                        "archfactory/wi-1042",
                        "Draft: Cache status",
                        true,
                        false,
                        List.of("GeneratedStub.java"),
                        "SIMULATED draft merge request. This URL is not a real GitLab merge request and it is never merged."),
                DecisionStatus.PENDING_APPROVAL,
                RunMetrics.empty()));
        when(runs.findById(run.getId())).thenReturn(Optional.of(run));

        ApprovalModels.ApprovalView view = service.decide(
                ApprovalTargetType.FACTORY_RUN,
                run.getId(),
                new ApprovalModels.ApprovalRequest("REJECT", "Omar Nasser", "Draft only."),
                "demo.architect");

        assertThat(run.getStatus()).isEqualTo(DecisionStatus.REJECTED);
        assertThat(view.note()).contains("not merged");
        assertThat(EnumSet.allOf(DecisionStatus.class)).containsExactlyInAnyOrder(
                DecisionStatus.RUNNING,
                DecisionStatus.PENDING_APPROVAL,
                DecisionStatus.APPROVED,
                DecisionStatus.REJECTED,
                DecisionStatus.FAILED);
    }

    @Test
    void reviewerNameIsRequired() {
        assertThatThrownBy(() -> service.decide(
                ApprovalTargetType.REVIEW,
                java.util.UUID.randomUUID(),
                new ApprovalModels.ApprovalRequest("APPROVE", "  ", "comment"),
                "demo.architect"))
                .isInstanceOf(ArchFactoryException.class)
                .hasMessageContaining("reviewerName");
    }
}
