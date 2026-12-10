package com.archfactory.approval;

import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/approvals")
public class ApprovalController {

    private final ApprovalService approvals;
    private final DemoActorResolver actors;

    public ApprovalController(ApprovalService approvals, DemoActorResolver actors) {
        this.approvals = approvals;
        this.actors = actors;
    }

    @PostMapping("/{type}/{id}")
    public ApprovalModels.ApprovalView decide(
            @PathVariable String type,
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalModels.ApprovalRequest request,
            HttpServletRequest http
    ) {
        return approvals.decide(ApprovalTargetType.parse(type), id, request, actors.resolve(http));
    }
}
