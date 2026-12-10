package com.archfactory.review;

import com.archfactory.support.ClasspathText;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class ChecklistLoader {

    static final String RESOURCE = "checklists/default-adr-checklist.json";

    private final ObjectMapper objectMapper;
    private volatile ChecklistDocument cached;

    public ChecklistLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ChecklistDocument load() {
        ChecklistDocument local = cached;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (cached == null) {
                cached = read();
            }
            return cached;
        }
    }

    private ChecklistDocument read() {
        try {
            ChecklistDocument document = objectMapper.readValue(ClasspathText.read(RESOURCE), ChecklistDocument.class);
            if (document.id() == null || document.id().isBlank()) {
                throw new IllegalStateException("Checklist id is missing");
            }
            if (document.items() == null || document.items().isEmpty()) {
                throw new IllegalStateException("Checklist has no items");
            }
            Set<String> ids = new HashSet<>();
            for (ChecklistDocument.ChecklistItem item : document.items()) {
                if (item.id() == null || item.id().isBlank()
                        || item.title() == null || item.title().isBlank()
                        || item.description() == null || item.description().isBlank()
                        || item.scoringGuidance() == null || item.scoringGuidance().isBlank()) {
                    throw new IllegalStateException("Checklist item is incomplete: " + item.id());
                }
                if (!ids.add(item.id())) {
                    throw new IllegalStateException("Duplicate checklist id " + item.id());
                }
            }
            return document;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot load ADR checklist", ex);
        }
    }
}
