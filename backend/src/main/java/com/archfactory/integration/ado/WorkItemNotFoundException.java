package com.archfactory.integration.ado;

import java.util.List;

public class WorkItemNotFoundException extends RuntimeException {

    public WorkItemNotFoundException(String id, List<String> knownIds) {
        super("No work item " + id + ". Known sample ids: " + String.join(", ", knownIds));
    }
}
