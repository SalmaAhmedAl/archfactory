package com.archfactory.mcp;

import com.archfactory.benchmark.BenchmarkController;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.DemoActorResolver;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class McpController {

    private final ArchFactoryProperties properties;
    private final McpService mcp;
    private final DemoActorResolver actors;

    public McpController(
            ArchFactoryProperties properties,
            com.archfactory.review.ChecklistLoader checklists,
            com.archfactory.review.ReviewService reviews,
            com.archfactory.benchmark.BenchmarkService benchmarks,
            BenchmarkController benchmarksApi,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper,
            DemoActorResolver actors
    ) {
        this.properties = properties;
        this.actors = actors;
        this.mcp = new McpService(checklists, reviews, benchmarks, () -> benchmarksApi.routing("ADR_REVIEW"), objectMapper);
    }

    @PostMapping("/mcp")
    public ResponseEntity<Map<String, Object>> handle(@RequestBody JsonNode body, HttpServletRequest http) {
        if (!properties.getMcp().isEnabled()) {
            return ResponseEntity.notFound().build();
        }
        Map<String, Object> response = mcp.handle(body, actors.resolve(http));
        if (response == null) {
            return ResponseEntity.accepted().build();
        }
        return ResponseEntity.ok(response);
    }
}
