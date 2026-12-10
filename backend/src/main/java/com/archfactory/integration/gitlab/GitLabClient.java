package com.archfactory.integration.gitlab;

import java.util.List;

/**
 * Opens a draft merge request only.
 * There is intentionally no merge operation. ArchFactory never merges and never deploys.
 */
public interface GitLabClient {

    DraftMergeRequest openDraft(OpenDraftRequest request);

    default List<DraftMergeRequest> recordedDrafts() {
        return List.of();
    }
}
