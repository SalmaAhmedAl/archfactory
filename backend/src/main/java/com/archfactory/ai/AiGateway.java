package com.archfactory.ai;

public interface AiGateway {

    String complete(AiCall call);

    default AiCompletion completeMeasured(AiCall call) {
        long started = System.nanoTime();
        String content = complete(call);
        long latency = Math.max(0, (System.nanoTime() - started) / 1_000_000L);
        int promptTokens = TokenEstimates.of(call.prompt());
        int completionTokens = TokenEstimates.of(content);
        return AiCompletion.estimated(content, "unspecified", "unspecified", true, latency, promptTokens, completionTokens);
    }
}
