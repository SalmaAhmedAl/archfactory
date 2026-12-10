package com.archfactory.testsupport;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditRecord;
import com.archfactory.audit.AuditRecorder;
import com.archfactory.audit.AuditSink;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public final class InMemoryAuditSink implements AuditSink {

    private final AtomicLong ids = new AtomicLong();
    private final List<AuditRecord> events = new ArrayList<>();

    @Override
    public AuditRecord append(AuditCommand command) {
        AuditRecord recorded = AuditRecorder.toRecord(command);
        AuditRecord withId = new AuditRecord(
                ids.incrementAndGet(),
                recorded.timestamp(),
                recorded.actor(),
                recorded.actionType(),
                recorded.module(),
                recorded.targetId(),
                recorded.modelName(),
                recorded.inputSha256(),
                recorded.outputSha256(),
                recorded.status());
        events.add(withId);
        return withId;
    }

    public List<AuditRecord> events() {
        return List.copyOf(events);
    }
}
