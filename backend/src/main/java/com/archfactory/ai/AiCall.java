package com.archfactory.ai;

/**
 * One model call. {@code prompt} is hashed for the audit log and is not persisted.
 * {@code modelId} is an optional provider id. Null uses the configured default.
 * The value {@code auto} asks the router to pick from approved models.
 * {@code taskType} is {@code FACTORY} or {@code ADR_REVIEW} when the caller knows it.
 */
public record AiCall(
        String module,
        String action,
        String actor,
        String targetId,
        String prompt,
        boolean json,
        String modelId,
        String taskType
) {
    public AiCall(String module, String action, String actor, String targetId, String prompt, boolean json) {
        this(module, action, actor, targetId, prompt, json, null, null);
    }

    public AiCall withModel(String pinnedModelId) {
        return new AiCall(module, action, actor, targetId, prompt, json, pinnedModelId, taskType);
    }

    public AiCall withTask(String task) {
        return new AiCall(module, action, actor, targetId, prompt, json, modelId, task);
    }
}
