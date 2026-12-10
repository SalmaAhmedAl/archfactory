package com.archfactory.approval;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.common.DecisionStatus;
import com.archfactory.factory.FactoryRun;
import com.archfactory.factory.FactoryRunRepository;
import com.archfactory.genui.UiSpecEntity;
import com.archfactory.genui.UiSpecRepository;
import com.archfactory.review.AdrReview;
import com.archfactory.review.AdrReviewRepository;
import com.archfactory.web.ArchFactoryException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class ApprovalService {

    private final AdrReviewRepository reviews;
    private final UiSpecRepository specs;
    private final FactoryRunRepository runs;
    private final ApprovalRepository approvals;
    private final AuditSink auditSink;

    public ApprovalService(
            AdrReviewRepository reviews,
            UiSpecRepository specs,
            FactoryRunRepository runs,
            ApprovalRepository approvals,
            AuditSink auditSink
    ) {
        this.reviews = reviews;
        this.specs = specs;
        this.runs = runs;
        this.approvals = approvals;
        this.auditSink = auditSink;
    }

    @Transactional
    public ApprovalModels.ApprovalView decide(
            ApprovalTargetType type,
            UUID id,
            ApprovalModels.ApprovalRequest request,
            String headerActor
    ) {
        String reviewer = request.reviewerName().trim();
        if (reviewer.isEmpty()) {
            throw ArchFactoryException.badRequest("reviewerName is required");
        }
        String decision = normalizeDecision(request.decision());
        DecisionStatus next = "APPROVE".equals(decision) ? DecisionStatus.APPROVED : DecisionStatus.REJECTED;
        DecisionStatus resulting = switch (type) {
            case REVIEW -> decideReview(id, next);
            case GENUI_SPEC -> decideSpec(id, next);
            case FACTORY_RUN -> decideRun(id, next);
        };
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        ApprovalDecision saved = approvals.save(ApprovalDecision.create(
                type, id, decision, reviewer, blankToNull(request.comment()), now));
        String input = decision + "\n" + reviewer + "\n" + nullToEmpty(request.comment()) + "\n" + nullToEmpty(headerActor);
        auditSink.append(AuditCommand.of(
                "approval",
                "APPROVAL_DECISION",
                reviewer,
                id.toString(),
                null,
                input,
                type.name() + " " + resulting.name(),
                "SUCCESS"));
        return new ApprovalModels.ApprovalView(
                saved.getId(),
                type.name(),
                id,
                decision,
                reviewer,
                saved.getComment(),
                resulting.name(),
                noteFor(type),
                saved.getCreatedAt());
    }

    private DecisionStatus decideReview(UUID id, DecisionStatus next) {
        AdrReview review = reviews.findById(id)
                .orElseThrow(() -> ArchFactoryException.notFound("Review not found"));
        ensurePending(review.getStatus(), "Review");
        review.decide(next);
        return review.getStatus();
    }

    private DecisionStatus decideSpec(UUID id, DecisionStatus next) {
        UiSpecEntity spec = specs.findById(id)
                .orElseThrow(() -> ArchFactoryException.notFound("UI spec not found"));
        ensurePending(spec.getStatus(), "UI spec");
        spec.decide(next);
        return spec.getStatus();
    }

    private DecisionStatus decideRun(UUID id, DecisionStatus next) {
        FactoryRun run = runs.findById(id)
                .orElseThrow(() -> ArchFactoryException.notFound("Factory run not found"));
        ensurePending(run.getStatus(), "Factory run");
        run.decide(next);
        return run.getStatus();
    }

    private static void ensurePending(DecisionStatus status, String label) {
        if (status != DecisionStatus.PENDING_APPROVAL) {
            throw ArchFactoryException.conflict(label + " is " + status + " and cannot be finalized again");
        }
    }

    private static String normalizeDecision(String raw) {
        if (raw == null) {
            throw ArchFactoryException.badRequest("decision must be APPROVE or REJECT");
        }
        String value = raw.trim().toUpperCase();
        if (!"APPROVE".equals(value) && !"REJECT".equals(value)) {
            throw ArchFactoryException.badRequest("decision must be APPROVE or REJECT");
        }
        return value;
    }

    private static String noteFor(ApprovalTargetType type) {
        if (type == ApprovalTargetType.FACTORY_RUN) {
            return "Approval records the human decision only. The draft merge request is not merged and nothing is deployed.";
        }
        return "Approval records the human decision only. Nothing is merged or deployed.";
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
