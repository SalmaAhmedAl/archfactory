package com.archfactory.audit;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public final class AuditRecorder {

    private AuditRecorder() {
    }

    public static AuditRecord toRecord(AuditCommand command) {
        String actor = command.actor() == null || command.actor().isBlank() ? "unknown" : command.actor().trim();
        return new AuditRecord(
                null,
                OffsetDateTime.now(ZoneOffset.UTC),
                actor,
                command.actionType(),
                command.module(),
                command.targetId(),
                command.modelName(),
                Sha256Hex.ofNullable(command.inputText()),
                Sha256Hex.ofNullable(command.outputText()),
                command.status()
        );
    }
}
