package com.archfactory.audit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditEventStore store;

    public AuditController(AuditEventStore store) {
        this.store = store;
    }

    @GetMapping
    public List<AuditRecord> list(
            @RequestParam(required = false) String module,
            @RequestParam(defaultValue = "100") int limit
    ) {
        int capped = Math.min(Math.max(limit, 1), 500);
        return store.list(module, capped);
    }
}
