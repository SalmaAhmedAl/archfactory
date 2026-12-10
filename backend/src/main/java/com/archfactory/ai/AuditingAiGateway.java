package com.archfactory.ai;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;

public class AuditingAiGateway implements AiGateway {

    private final AiGateway delegate;
    private final AuditSink auditSink;
    private final String modelName;

    public AuditingAiGateway(AiGateway delegate, AuditSink auditSink, String modelName) {
        this.delegate = delegate;
        this.auditSink = auditSink;
        this.modelName = modelName;
    }

    @Override
    public String complete(AiCall call) {
        try {
            String output = delegate.complete(call);
            auditSink.append(AuditCommand.of(
                    call.module(), call.action(), call.actor(), call.targetId(), modelName,
                    call.prompt(), output, "SUCCESS"));
            return output;
        } catch (RuntimeException ex) {
            auditSink.append(AuditCommand.of(
                    call.module(), call.action(), call.actor(), call.targetId(), modelName,
                    call.prompt(), ex.getClass().getSimpleName(), "FAILED"));
            throw ex;
        }
    }
}
