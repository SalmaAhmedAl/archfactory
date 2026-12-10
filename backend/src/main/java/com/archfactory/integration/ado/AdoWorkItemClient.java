package com.archfactory.integration.ado;

import java.util.List;

public interface AdoWorkItemClient {

    WorkItem getWorkItem(String id);

    List<WorkItem> listWorkItems();
}
