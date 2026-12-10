package com.archfactory.integration.ado;

import com.archfactory.support.ClasspathText;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MockAdoWorkItemClient implements AdoWorkItemClient {

    static final String RESOURCE = "sample-data/ado/work-items.json";

    private final Map<String, WorkItem> items;
    private final List<WorkItem> ordered;

    public MockAdoWorkItemClient() {
        this(new ObjectMapper());
    }

    public MockAdoWorkItemClient(ObjectMapper objectMapper) {
        try {
            File file = objectMapper.readValue(ClasspathText.read(RESOURCE), File.class);
            if (file.items == null || file.items.isEmpty()) {
                throw new IllegalStateException("Sample work item file is empty");
            }
            Map<String, WorkItem> loaded = new LinkedHashMap<>();
            for (WorkItem item : file.items) {
                loaded.put(item.id(), item);
            }
            this.items = Map.copyOf(loaded);
            this.ordered = List.copyOf(file.items);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot load sample Azure DevOps work items", ex);
        }
    }

    @Override
    public WorkItem getWorkItem(String id) {
        WorkItem item = items.get(id);
        if (item == null) {
            throw new WorkItemNotFoundException(id, List.copyOf(items.keySet()));
        }
        return item;
    }

    @Override
    public List<WorkItem> listWorkItems() {
        return ordered;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class File {
        public List<WorkItem> items;
    }
}
