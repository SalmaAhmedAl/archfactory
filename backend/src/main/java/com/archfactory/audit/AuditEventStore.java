package com.archfactory.audit;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Insert and read only. There is no update or delete method.
 * The database trigger on audit_event rejects UPDATE and DELETE even if a future caller tries.
 */
@Repository
public class AuditEventStore implements AuditSink {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditRecord append(AuditCommand command) {
        AuditEvent event = AuditEvent.from(AuditRecorder.toRecord(command));
        entityManager.persist(event);
        entityManager.flush();
        return event.toRecord();
    }

    @Transactional(readOnly = true)
    public List<AuditRecord> list(String module, int limit) {
        boolean filtered = module != null && !module.isBlank();
        String ql = filtered
                ? "select e from AuditEvent e where e.module = :module order by e.timestamp desc"
                : "select e from AuditEvent e order by e.timestamp desc";
        TypedQuery<AuditEvent> query = entityManager.createQuery(ql, AuditEvent.class);
        if (filtered) {
            query.setParameter("module", module.trim());
        }
        query.setMaxResults(limit);
        return query.getResultList().stream().map(AuditEvent::toRecord).toList();
    }
}
