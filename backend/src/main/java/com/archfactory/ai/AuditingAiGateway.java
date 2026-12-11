package com.archfactory.ai;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;

public class AuditingAiGateway implements AiGateway {

    private final AiGateway delegate;
    private final AuditSink auditSink;
    private final String fallbackModelName;

    public AuditingAiGateway(AiGateway delegate, AuditSink auditSink, String modelName) {
        this.delegate = delegate;
        this.auditSink = auditSink;
        this.fallbackModelName = modelName;
    }

    @Override
    public String complete(AiCall call) {
        return completeMeasured(call).content();
    }

    @Override
    public AiCompletion completeMeasured(AiCall call) {
        try {
            AiCompletion completion = delegate.completeMeasured(call);
            auditSink.append(AuditCommand.of(
                    call.module(),
                    call.action(),
                    call.actor(),
                    call.targetId(),
                    modelOf(completion),
                    call.prompt(),
                    completion.content(),
                    "SUCCESS"));
            return completion;
        } catch (ProviderBlockedException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            auditSink.append(AuditCommand.of(
                    call.module(),
                    call.action(),
                    call.actor(),
                    call.targetId(),
                    fallbackModelName,
                    call.prompt(),
                    ex.getClass().getSimpleName(),
                    "FAILED"));
            throw ex;
        }
    }

    private String modelOf(AiCompletion completion) {
        String model = completion.modelName();
        if (model == null || model.isBlank() || "unspecified".equals(model)) {
            return fallbackModelName;
        }
        return model;
    }
}
