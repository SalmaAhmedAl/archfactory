package com.archfactory.ai;

/**
 * Model output plus the measurements the benchmark board stores.
 * Token counts are estimates when {@code tokensEstimated} is true.
 */
public record AiCompletion(
        String content,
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
    public static AiCompletion estimated(
            String content,
            String providerId,
            String modelName,
            boolean local,
            long latencyMs,
            int promptTokens,
            int completionTokens
    ) {
        int prompt = Math.max(0, promptTokens);
        int completion = Math.max(0, completionTokens);
        return new AiCompletion(
                content,
                providerId,
                modelName,
                local,
                Math.max(0, latencyMs),
                prompt,
                completion,
                prompt + completion,
                true,
                "default",
                null);
    }

    public AiCompletion withRouting(String providerId, String modelName, boolean local, String routingMode, String rationale) {
        return new AiCompletion(
                content,
                providerId,
                modelName,
                local,
                latencyMs,
                promptTokens,
                completionTokens,
                totalTokens,
                tokensEstimated,
                routingMode,
                rationale);
    }
}
