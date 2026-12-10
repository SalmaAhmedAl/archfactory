package com.archfactory.approval;

import com.archfactory.web.ArchFactoryException;

public enum ApprovalTargetType {
    REVIEW,
    GENUI_SPEC,
    FACTORY_RUN;

    public static ApprovalTargetType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ArchFactoryException.badRequest("Approval type is required");
        }
        String normalized = raw.trim().toUpperCase().replace('-', '_');
        try {
            return ApprovalTargetType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw ArchFactoryException.badRequest("Approval type must be REVIEW, GENUI_SPEC, or FACTORY_RUN");
        }
    }
}
