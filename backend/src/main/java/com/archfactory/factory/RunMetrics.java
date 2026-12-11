package com.archfactory.factory;

import com.archfactory.ai.AiCompletion;

public record RunMetrics(
        String providerId,
        String modelName,
        boolean local,
        long latencyMs,
        int promptTokens,
        int completionTokens,
        int totalTokens,
        boolean tokensEstimated,
        String routingMode,
        String routingRationale
) {
    public static RunMetrics empty() {
        return new RunMetrics(null, null, true, 0, 0, 0, 0, true, "default", null);
    }

    public RunMetrics plus(AiCompletion completion) {
        if (completion == null) {
            return this;
        }
        String provider = providerId == null ? completion.providerId() : providerId;
        String model = modelName == null ? completion.modelName() : modelName;
        String mode = routingMode == null || "default".equals(routingMode) ? completion.routingMode() : routingMode;
        String rationale = routingRationale == null || routingRationale.isBlank()
                ? completion.routingRationale()
                : routingRationale;
        return new RunMetrics(
                provider,
                model,
                completion.local(),
                latencyMs + Math.max(0, completion.latencyMs()),
                promptTokens + Math.max(0, completion.promptTokens()),
                completionTokens + Math.max(0, completion.completionTokens()),
                totalTokens + Math.max(0, completion.totalTokens()),
                tokensEstimated || completion.tokensEstimated(),
                mode == null ? "default" : mode,
                rationale);
    }

    public RunMetrics plus(RunMetrics other) {
        if (other == null) {
            return this;
        }
        return new RunMetrics(
                providerId == null ? other.providerId() : providerId,
                modelName == null ? other.modelName() : modelName,
                local,
                latencyMs + Math.max(0, other.latencyMs()),
                promptTokens + Math.max(0, other.promptTokens()),
                completionTokens + Math.max(0, other.completionTokens()),
                totalTokens + Math.max(0, other.totalTokens()),
                tokensEstimated || other.tokensEstimated(),
                routingMode == null || "default".equals(routingMode) ? other.routingMode() : routingMode,
                routingRationale == null || routingRationale.isBlank() ? other.routingRationale() : routingRationale);
    }
}
