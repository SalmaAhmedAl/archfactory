package com.archfactory.audit;

public interface AuditSink {

    AuditRecord append(AuditCommand command);
}
