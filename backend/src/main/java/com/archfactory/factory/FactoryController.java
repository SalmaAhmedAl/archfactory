package com.archfactory.factory;

import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.DraftMergeRequest;
import com.archfactory.integration.gitlab.GitLabClient;
import com.archfactory.review.ReviewModels;
import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/factory")
public class FactoryController {

    private final FactoryService factory;
    private final AdoWorkItemClient ado;
    private final GitLabClient gitLab;
    private final DemoActorResolver actors;
    private final WebhookGate webhooks;

    public FactoryController(
            FactoryService factory,
            AdoWorkItemClient ado,
            GitLabClient gitLab,
            DemoActorResolver actors,
            WebhookGate webhooks
    ) {
        this.factory = factory;
        this.ado = ado;
        this.gitLab = gitLab;
        this.actors = actors;
        this.webhooks = webhooks;
    }

    @PostMapping("/runs")
    public ResponseEntity<FactoryModels.FactoryRunView> start(
            @Valid @RequestBody FactoryModels.StartRunRequest request,
            HttpServletRequest http
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(factory.start(request.workItemId(), actors.resolve(http)));
    }

    @PostMapping("/runs/automated")
    public ResponseEntity<FactoryModels.FactoryRunView> startAutomated(
            @Valid @RequestBody FactoryModels.StartRunRequest request,
            HttpServletRequest http
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(factory.startAutomated(request.workItemId(), actors.resolve(http), request.modelId()));
    }

    @PostMapping("/webhooks/work-item")
    public ResponseEntity<FactoryModels.FactoryRunView> webhook(
            @RequestBody WorkItemWebhook body,
            @RequestHeader(value = WebhookGate.SECRET_HEADER, required = false) String secret,
            @RequestHeader(value = "X-Archfactory-Delivery-Id", required = false) String deliveryHeader
    ) {
        if (!webhooks.enabled()) {
            return ResponseEntity.notFound().build();
        }
        // TODO(real-integration): verify the provider HMAC signature of the raw body. The shared secret below is a local stand-in.
        webhooks.authorize(secret);
        String deliveryId = firstNonBlank(deliveryHeader, body.deliveryId());
        WorkItem item = resolveWebhookItem(body);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(factory.startAutomated(item, "webhook", body.modelId(), deliveryId));
    }

    @GetMapping("/runs")
    public List<FactoryModels.FactoryRunView> list() {
        return factory.list();
    }

    @GetMapping("/runs/{id}")
    public FactoryModels.FactoryRunView get(@PathVariable UUID id) {
        return factory.get(id);
    }

    @PostMapping("/runs/{id}/submit-review")
    public ReviewModels.ReviewView submitReview(@PathVariable UUID id, HttpServletRequest http) {
        return factory.submitReview(id, actors.resolve(http));
    }

    @GetMapping("/work-items")
    public List<WorkItem> workItems() {
        return ado.listWorkItems();
    }

    @GetMapping("/simulated-merge-requests")
    public List<DraftMergeRequest> simulatedMergeRequests() {
        return gitLab.recordedDrafts();
    }

    private WorkItem resolveWebhookItem(WorkItemWebhook body) {
        boolean described = body.title() != null && !body.title().isBlank();
        if (!described) {
            if (body.id() == null || body.id().isBlank()) {
                throw com.archfactory.web.ArchFactoryException.badRequest("Webhook work item id is required");
            }
            return ado.getWorkItem(body.id());
        }
        if (body.id() == null || body.id().isBlank()) {
            throw com.archfactory.web.ArchFactoryException.badRequest("Webhook work item id is required");
        }
        return new WorkItem(
                body.id(),
                body.title(),
                body.description() == null ? "" : body.description(),
                body.acceptanceCriteria() == null ? List.of() : body.acceptanceCriteria());
    }

    private static String firstNonBlank(String left, String right) {
        if (left != null && !left.isBlank()) {
            return left.trim();
        }
        if (right != null && !right.isBlank()) {
            return right.trim();
        }
        return null;
    }

    public record WorkItemWebhook(
            @Size(max = 40) String id,
            @Size(max = 500) String title,
            @Size(max = 20000) String description,
            List<@Size(max = 500) String> acceptanceCriteria,
            @Size(max = 80) String modelId,
            @Size(max = 120) String deliveryId
    ) {
    }
}
