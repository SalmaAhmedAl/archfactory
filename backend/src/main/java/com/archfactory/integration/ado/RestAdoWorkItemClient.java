package com.archfactory.integration.ado;

import com.archfactory.config.ArchFactoryProperties;

import java.util.List;

public class RestAdoWorkItemClient implements AdoWorkItemClient {

    @SuppressWarnings("unused")
    private final ArchFactoryProperties properties;

    public RestAdoWorkItemClient(ArchFactoryProperties properties) {
        this.properties = properties;
    }

    @Override
    public WorkItem getWorkItem(String id) {
        // TODO(real-integration): GET https://dev.azure.com/{org}/{project}/_apis/wit/workitems/{id}?api-version=7.1
        // Authorization is Basic base64(":" + AZURE_DEVOPS_PAT). The PAT must be read-only.
        // Map System.Title, System.Description, and Microsoft.VSTS.Common.AcceptanceCriteria.
        // Do not log the PAT. Do not request write scopes. This stub never calls Azure DevOps.
        throw new UnsupportedOperationException(
                "Real Azure DevOps client is not enabled. Refusing to call Azure DevOps. See TODO(real-integration) in RestAdoWorkItemClient.");
    }

    @Override
    public List<WorkItem> listWorkItems() {
        // TODO(real-integration): WIQL query against the same org and project, still with a read-only PAT.
        throw new UnsupportedOperationException(
                "Real Azure DevOps client is not enabled. Refusing to call Azure DevOps. See TODO(real-integration) in RestAdoWorkItemClient.");
    }
}
