package com.archfactory.audit;

import java.time.OffsetDateTime;

public record AuditRecord(
        Long id,
        OffsetDateTime timestamp,
        String actor,
        String actionType,
        String module,
        String targetId,
        String modelName,
        String inputSha256,
        String outputSha256,
        String status
) {
}
