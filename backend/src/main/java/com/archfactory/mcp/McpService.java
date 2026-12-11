package com.archfactory.mcp;

import com.archfactory.benchmark.BenchmarkModels;
import com.archfactory.benchmark.BenchmarkService;
import com.archfactory.review.ChecklistDocument;
import com.archfactory.review.ChecklistLoader;
import com.archfactory.review.ReviewModels;
import com.archfactory.review.ReviewService;
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only MCP JSON-RPC handler. It does not approve, merge, or start a factory run.
 */
public class McpService {

    static final List<String> TOOL_NAMES = List.of(
            "get_adr_checklist",
            "score_adr_readonly",
            "list_benchmark_results",
            "get_self_benchmark_trend",
            "get_routing_recommendation");

    private static final Set<String> WRITE_NAMES = Set.of(
            "approve", "reject", "merge", "deploy", "start", "start_factory", "open_draft",
            "delete", "create_review", "update", "write");

    private final ChecklistLoader checklists;
    private final ReviewService reviews;
    private final BenchmarkService benchmarks;
    private final java.util.function.Supplier<BenchmarkModels.RoutingView> routingSupplier;
    private final ObjectMapper objectMapper;

    public McpService(
            ChecklistLoader checklists,
            ReviewService reviews,
            BenchmarkService benchmarks,
            java.util.function.Supplier<BenchmarkModels.RoutingView> routingSupplier,
            ObjectMapper objectMapper
    ) {
        this.checklists = checklists;
        this.reviews = reviews;
        this.benchmarks = benchmarks;
        this.routingSupplier = routingSupplier;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> handle(JsonNode request, String actor) {
        String method = request.path("method").asText("");
        JsonNode id = request.get("id");
        if ("notifications/initialized".equals(method) || "initialized".equals(method)) {
            return null;
        }
        try {
            Object result = switch (method) {
                case "initialize" -> initialize();
                case "ping" -> Map.of();
                case "tools/list" -> Map.of("tools", toolDefinitions());
                case "tools/call" -> callTool(request.path("params"), actor);
                default -> throw new McpException(-32601, "Method not found");
            };
            return result(id, result);
        } catch (McpException ex) {
            return error(id, ex.code(), ex.getMessage());
        } catch (ArchFactoryException ex) {
            return error(id, -32000, ex.getMessage());
        } catch (RuntimeException ex) {
            return error(id, -32000, "MCP request failed");
        }
    }

    private Object callTool(JsonNode params, String actor) {
        String name = params.path("name").asText("");
        if (name.isBlank()) {
            throw new McpException(-32602, "Tool name is required");
        }
        String normalized = name.trim().toLowerCase();
        if (WRITE_NAMES.contains(normalized) || normalized.contains("approve") || normalized.contains("merge")
                || normalized.contains("delete") || normalized.contains("deploy")) {
            throw new McpException(-32601, "ArchFactory MCP is read-only and refuses " + name);
        }
        JsonNode arguments = params.path("arguments");
        Object payload = switch (name) {
            case "get_adr_checklist" -> checklistPayload();
            case "score_adr_readonly" -> score(arguments, actor);
            case "list_benchmark_results" -> benchmarks.list().stream().limit(20).toList();
            case "get_self_benchmark_trend" -> benchmarks.trend("ArchFactory");
            case "get_routing_recommendation" -> routingSupplier.get();
            default -> throw new McpException(-32601, "Unknown read-only tool " + name);
        };
        return Map.of(
                "content", List.of(Map.of("type", "text", "text", write(payload))),
                "isError", false);
    }

    private Map<String, Object> checklistPayload() {
        ChecklistDocument document = checklists.load();
        return Map.of(
                "id", document.id(),
                "version", document.version() == null ? "" : document.version(),
                "placeholder", true,
                "items", document.items());
    }

    private ReviewModels.ReviewView score(JsonNode arguments, String actor) {
        String markdown = arguments.path("markdown").asText("");
        return reviews.scoreReadonly(markdown, actor, null).view();
    }

    private List<Map<String, Object>> toolDefinitions() {
        return List.of(
                tool("get_adr_checklist", "Read the active ADR governance checklist. This checklist is a demo placeholder."),
                tool("score_adr_readonly", "Score ADR markdown against the checklist without saving a review or approving it.",
                        Map.of("markdown", Map.of("type", "string"))),
                tool("list_benchmark_results", "List recent benchmark comparisons. Prompts and code stubs are not returned."),
                tool("get_self_benchmark_trend", "ArchFactory ADR scores over time. The subject is ArchFactory."),
                tool("get_routing_recommendation", "Current adaptive router recommendation. This does not change the selected model."));
    }

    private Map<String, Object> tool(String name, String description) {
        return tool(name, description, Map.of());
    }

    private Map<String, Object> tool(String name, String description, Map<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        return Map.of("name", name, "description", description, "inputSchema", schema);
    }

    private Map<String, Object> initialize() {
        return Map.of(
                "protocolVersion", "2024-11-05",
                "capabilities", Map.of("tools", Map.of()),
                "serverInfo", Map.of("name", "archfactory", "version", "0.1.0"));
    }

    private Map<String, Object> result(JsonNode id, Object value) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("id", id == null || id.isNull() ? null : objectMapper.convertValue(id, Object.class));
        body.put("result", value);
        return body;
    }

    private Map<String, Object> error(JsonNode id, int code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("id", id == null || id.isNull() ? null : objectMapper.convertValue(id, Object.class));
        body.put("error", Map.of("code", code, "message", message));
        return body;
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    static final class McpException extends RuntimeException {
        private final int code;

        McpException(int code, String message) {
            super(message);
            this.code = code;
        }

        int code() {
            return code;
        }
    }
}
