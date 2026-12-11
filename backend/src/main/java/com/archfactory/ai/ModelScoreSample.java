package com.archfactory.ai;

public record ModelScoreSample(
        String providerId,
        String modelName,
        Double overallScore,
        boolean schemaValid,
        int errorCount,
        long latencyMs
) {
}
