package com.archfactory.audit;

/**
 * Transient carrier for an audit write. Raw text is hashed before it is stored and must not be logged.
 */
public record AuditCommand(
        String module,
        String actionType,
        String actor,
        String targetId,
        String modelName,
        String inputText,
        String outputText,
        String status
) {
    public static AuditCommand of(
            String module,
            String actionType,
            String actor,
            String targetId,
            String modelName,
            String inputText,
            String outputText,
            String status
    ) {
        return new AuditCommand(module, actionType, actor, targetId, modelName, inputText, outputText, status);
    }
}
