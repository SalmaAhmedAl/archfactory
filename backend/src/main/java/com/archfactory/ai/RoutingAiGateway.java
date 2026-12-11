package com.archfactory.ai;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.web.ArchFactoryException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The only selector of which configured model receives a call.
 * External providers are refused before {@link CompatibleHttpGateway} is invoked.
 */
public class RoutingAiGateway implements AiGateway {

    private final List<ConfiguredProvider> providers;
    private final ConfiguredProvider defaultProvider;
    private final boolean allowExternal;
    private final String routingMode;
    private final OllamaAiGateway ollama;
    private final CompatibleHttpGateway http;
    private final ModelScoreHistory history;
    private final AuditSink auditSink;

    public RoutingAiGateway(
            List<ConfiguredProvider> providers,
            ConfiguredProvider defaultProvider,
            boolean allowExternal,
            String routingMode,
            OllamaAiGateway ollama,
            CompatibleHttpGateway http,
            ModelScoreHistory history,
            AuditSink auditSink
    ) {
        this.providers = List.copyOf(providers);
        this.defaultProvider = defaultProvider;
        this.allowExternal = allowExternal;
        this.routingMode = routingMode == null ? "default" : routingMode;
        this.ollama = ollama;
        this.http = http;
        this.history = history == null ? ModelScoreHistory.empty() : history;
        this.auditSink = auditSink;
    }

    public List<ConfiguredProvider> providers() {
        return providers;
    }

    public boolean allowExternal() {
        return allowExternal;
    }

    public String routingMode() {
        return routingMode;
    }

    public RoutingDecision preview(String requestedModelId, String taskType) {
        return select(requestedModelId, taskType);
    }

    public RoutingDecision recommend(String taskType) {
        RoutingDecision auto = adaptive(taskType);
        if ("auto".equalsIgnoreCase(routingMode)) {
            return auto;
        }
        RoutingDecision current = allow(defaultProvider, "default",
                "Configured routing mode is default. Using local provider " + defaultProvider.id() + ".");
        String rationale = current.rationale() + " Auto would select " + auto.providerId() + ". " + auto.rationale();
        return new RoutingDecision(current.providerId(), current.modelName(), current.local(), current.allowed(), "default", rationale);
    }

    @Override
    public String complete(AiCall call) {
        return completeMeasured(call).content();
    }

    @Override
    public AiCompletion completeMeasured(AiCall call) {
        String task = taskOf(call);
        RoutingDecision decision = select(call.modelId(), task);
        if (!decision.allowed()) {
            String reason = "External provider " + decision.providerId()
                    + " is not approved. Set ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true and approved=true for that provider. The prompt was not sent.";
            auditSink.append(AuditCommand.of(
                    "ai",
                    "AI_PROVIDER_BLOCKED",
                    actor(call),
                    decision.providerId(),
                    decision.modelName(),
                    decision.providerId() + "\n" + task + "\n" + reason,
                    reason,
                    "FAILED"));
            throw new ProviderBlockedException(reason);
        }
        auditSink.append(AuditCommand.of(
                "ai",
                "AI_ROUTE_SELECTED",
                actor(call),
                decision.providerId(),
                decision.modelName(),
                task + "\n" + nullToEmpty(call.modelId()) + "\n" + decision.mode(),
                decision.rationale(),
                "SUCCESS"));
        ConfiguredProvider provider = require(decision.providerId());
        AiCall targeted = new AiCall(
                call.module(),
                call.action(),
                call.actor(),
                call.targetId(),
                call.prompt(),
                call.json(),
                provider.model(),
                task);
        AiCompletion raw = provider.ollama()
                ? ollama.completeMeasured(targeted)
                : http.completeMeasured(targeted, provider);
        return raw.withRouting(provider.id(), provider.model(), provider.local(), decision.mode(), decision.rationale());
    }

    private RoutingDecision select(String requested, String task) {
        if (requested != null && !requested.isBlank() && !"auto".equalsIgnoreCase(requested)) {
            ConfiguredProvider provider = find(requested);
            if (provider == null) {
                throw ArchFactoryException.badRequest("Unknown model provider " + requested);
            }
            return allow(provider, "explicit", "Explicit provider " + provider.id() + ".");
        }
        boolean auto = "auto".equalsIgnoreCase(requested)
                || ((requested == null || requested.isBlank()) && "auto".equalsIgnoreCase(routingMode));
        if (auto) {
            return adaptive(task);
        }
        return allow(defaultProvider, "default", "Default local provider " + defaultProvider.id() + ".");
    }

    private RoutingDecision adaptive(String task) {
        List<ModelScoreSample> samples = scored(history.recent(task, 100));
        String source = task;
        if (samples.isEmpty() && !"ADR_REVIEW".equals(task)) {
            samples = scored(history.recent("ADR_REVIEW", 100));
            source = "ADR_REVIEW";
        }
        List<ConfiguredProvider> selectable = providers.stream()
                .filter(provider -> provider.selectable(allowExternal))
                .toList();
        Map<String, List<ModelScoreSample>> byProvider = new LinkedHashMap<>();
        for (ModelScoreSample sample : samples) {
            if (sample.providerId() == null) {
                continue;
            }
            byProvider.computeIfAbsent(sample.providerId(), ignored -> new ArrayList<>()).add(sample);
        }
        ConfiguredProvider best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        double bestPass = -1;
        long bestLatency = Long.MAX_VALUE;
        StringBuilder basis = new StringBuilder();
        if (!source.equals(task)) {
            basis.append("No scored ").append(task).append(" history; used ").append(source).append(" scores. ");
        }
        for (ConfiguredProvider provider : selectable) {
            List<ModelScoreSample> rows = byProvider.getOrDefault(provider.id(), List.of());
            if (rows.isEmpty()) {
                continue;
            }
            double average = rows.stream().mapToDouble(row -> row.overallScore() == null ? 0 : row.overallScore()).average().orElse(0);
            long passed = rows.stream().filter(row -> row.schemaValid() && row.errorCount() == 0).count();
            double passRate = (double) passed / rows.size();
            long latency = Math.round(rows.stream().mapToLong(ModelScoreSample::latencyMs).average().orElse(0));
            basis.append(provider.id())
                    .append(" avg=").append(format(average))
                    .append(" pass=").append(format(passRate))
                    .append(" latencyMs=").append(latency)
                    .append("; ");
            if (better(average, passRate, latency, bestScore, bestPass, bestLatency)) {
                best = provider;
                bestScore = average;
                bestPass = passRate;
                bestLatency = latency;
            }
        }
        if (best == null) {
            return allow(defaultProvider, "auto",
                    "No scored history for an approved model. Fell back to default local provider " + defaultProvider.id() + ".");
        }
        return allow(best, "auto", "Auto selected " + best.id() + " for " + task + " from " + source + " scores. " + basis);
    }

    private static boolean better(
            double score,
            double passRate,
            long latency,
            double bestScore,
            double bestPass,
            long bestLatency
    ) {
        if (score > bestScore + 0.0001) {
            return true;
        }
        if (Math.abs(score - bestScore) > 0.0001) {
            return false;
        }
        if (passRate > bestPass + 0.0001) {
            return true;
        }
        if (Math.abs(passRate - bestPass) > 0.0001) {
            return false;
        }
        return latency < bestLatency;
    }

    private RoutingDecision allow(ConfiguredProvider provider, String mode, String rationale) {
        boolean allowed = provider.local() || (allowExternal && provider.approved());
        return new RoutingDecision(provider.id(), provider.model(), provider.local(), allowed, mode, rationale);
    }

    private ConfiguredProvider require(String id) {
        ConfiguredProvider provider = find(id);
        if (provider == null) {
            throw ArchFactoryException.badRequest("Unknown model provider " + id);
        }
        return provider;
    }

    private ConfiguredProvider find(String id) {
        for (ConfiguredProvider provider : providers) {
            if (provider.id().equalsIgnoreCase(id) || provider.model().equalsIgnoreCase(id)) {
                return provider;
            }
        }
        return null;
    }

    private static List<ModelScoreSample> scored(List<ModelScoreSample> samples) {
        if (samples == null || samples.isEmpty()) {
            return List.of();
        }
        return samples.stream()
                .filter(sample -> sample.overallScore() != null)
                .sorted(Comparator.comparing(ModelScoreSample::providerId, Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    private static String taskOf(AiCall call) {
        if (call.taskType() != null && !call.taskType().isBlank()) {
            return call.taskType();
        }
        if ("review".equals(call.module())) {
            return "ADR_REVIEW";
        }
        if ("factory".equals(call.module())) {
            return "FACTORY";
        }
        return "ADR_REVIEW";
    }

    private static String actor(AiCall call) {
        return call.actor() == null || call.actor().isBlank() ? "unknown" : call.actor();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
