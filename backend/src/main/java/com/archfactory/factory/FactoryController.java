package com.archfactory.factory;

import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.WorkItem;
import com.archfactory.integration.gitlab.DraftMergeRequest;
import com.archfactory.integration.gitlab.GitLabClient;
import com.archfactory.review.ReviewModels;
import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    public FactoryController(
            FactoryService factory,
            AdoWorkItemClient ado,
            GitLabClient gitLab,
            DemoActorResolver actors
    ) {
        this.factory = factory;
        this.ado = ado;
        this.gitLab = gitLab;
        this.actors = actors;
    }

    @PostMapping("/runs")
    public ResponseEntity<FactoryModels.FactoryRunView> start(
            @Valid @RequestBody FactoryModels.StartRunRequest request,
            HttpServletRequest http
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(factory.start(request.workItemId(), actors.resolve(http)));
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
}
