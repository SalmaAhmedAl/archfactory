package com.archfactory.factory;

import java.util.UUID;

public record FactoryBenchmarkSample(
        UUID factoryRunId,
        String actor,
        String providerId,
        String modelName,
        boolean localModel,
        long latencyMs,
        int promptTokens,
        int completionTokens,
        int totalTokens,
        boolean tokensEstimated,
        Double overallScore,
        String criterionScoresJson,
        Boolean schemaValid,
        int errorCount,
        String routingMode,
        String routingRationale
) {
}
