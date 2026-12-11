package com.archfactory.ai;

public record RoutingDecision(
        String providerId,
        String modelName,
        boolean local,
        boolean allowed,
        String mode,
        String rationale
) {
}
