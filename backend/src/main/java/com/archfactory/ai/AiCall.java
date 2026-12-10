package com.archfactory.ai;

/**
 * One local model call. {@code prompt} is hashed for the audit log and is not persisted.
 */
public record AiCall(
        String module,
        String action,
        String actor,
        String targetId,
        String prompt,
        boolean json
) {
}
