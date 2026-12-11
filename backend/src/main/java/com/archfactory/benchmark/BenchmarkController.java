package com.archfactory.benchmark;

import com.archfactory.ai.RoutingAiGateway;
import com.archfactory.ai.RoutingDecision;
import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class BenchmarkController {

    private final BenchmarkService benchmarks;
    private final RoutingAiGateway router;
    private final DemoActorResolver actors;

    public BenchmarkController(BenchmarkService benchmarks, RoutingAiGateway router, DemoActorResolver actors) {
        this.benchmarks = benchmarks;
        this.router = router;
        this.actors = actors;
    }

    @PostMapping("/benchmarks")
    public BenchmarkModels.RunView create(
            @Valid @RequestBody BenchmarkModels.BenchmarkRequest request,
            HttpServletRequest http
    ) {
        return benchmarks.run(request, actors.resolve(http));
    }

    @GetMapping("/benchmarks")
    public List<BenchmarkModels.RunView> list() {
        return benchmarks.list();
    }

    @GetMapping("/benchmarks/{id:[0-9a-fA-F-]{36}}")
    public BenchmarkModels.RunView get(@PathVariable UUID id) {
        return benchmarks.get(id);
    }

    @GetMapping("/benchmarks/trend")
    public List<BenchmarkModels.TrendPoint> trend(@RequestParam(defaultValue = "ArchFactory") String subject) {
        return benchmarks.trend(subject);
    }

    @GetMapping("/benchmarks/board")
    public BenchmarkModels.BoardView board() {
        BenchmarkModels.RunView latest = benchmarks.list().stream()
                .filter(run -> !run.selfBenchmark())
                .findFirst()
                .orElse(null);
        return new BenchmarkModels.BoardView(latest, benchmarks.trend("ArchFactory"), routing("ADR_REVIEW"));
    }

    @GetMapping("/ai/providers")
    public List<BenchmarkModels.ProviderView> providers() {
        return router.providers().stream()
                .map(provider -> new BenchmarkModels.ProviderView(
                        provider.id(),
                        provider.kind(),
                        provider.model(),
                        provider.local(),
                        provider.approved(),
                        provider.selectable(router.allowExternal())))
                .toList();
    }

    @GetMapping("/ai/routing")
    public BenchmarkModels.RoutingView routing(@RequestParam(defaultValue = "ADR_REVIEW") String task) {
        RoutingDecision auto = router.preview("auto", task);
        RoutingDecision active = "auto".equalsIgnoreCase(router.routingMode())
                ? auto
                : router.preview(null, task);
        return BenchmarkModels.RoutingView.from(router.routingMode(), active, auto);
    }
}
