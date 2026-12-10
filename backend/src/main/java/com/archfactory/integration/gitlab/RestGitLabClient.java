package com.archfactory.integration.gitlab;

import com.archfactory.config.ArchFactoryProperties;

public class RestGitLabClient implements GitLabClient {

    @SuppressWarnings("unused")
    private final ArchFactoryProperties properties;

    public RestGitLabClient(ArchFactoryProperties properties) {
        this.properties = properties;
    }

    @Override
    public DraftMergeRequest openDraft(OpenDraftRequest request) {
        // TODO(real-integration): POST {GITLAB_BASE_URL}/api/v4/projects/{GITLAB_PROJECT_ID}/merge_requests
        // Header PRIVATE-TOKEN: GITLAB_TOKEN. The token must be scoped to the sandbox project only
        // and must not include permission to merge. Body: source_branch, target_branch, title, description.
        // Create the branch and files first with the repository commits API, then open the merge request as a draft
        // (merge request field draft=true, or the older work_in_progress=true).
        // Never call PUT .../merge_requests/:iid/merge. Never call a deploy API. Never log the token.
        // This stub does not call GitLab.
        throw new UnsupportedOperationException(
                "Real GitLab client is not enabled. Refusing to call GitLab. See TODO(real-integration) in RestGitLabClient.");
    }
}
