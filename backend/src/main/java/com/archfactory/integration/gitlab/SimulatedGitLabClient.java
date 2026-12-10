package com.archfactory.integration.gitlab;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public class SimulatedGitLabClient implements GitLabClient {

    private final AtomicInteger sequence = new AtomicInteger();
    private final List<DraftMergeRequest> recorded = new CopyOnWriteArrayList<>();

    @Override
    public DraftMergeRequest openDraft(OpenDraftRequest request) {
        int number = sequence.incrementAndGet();
        DraftMergeRequest mergeRequest = new DraftMergeRequest(
                "https://gitlab.example.invalid/sandbox/archfactory/-/merge_requests/SIMULATED-" + number,
                request.branch(),
                request.title(),
                true,
                false,
                List.copyOf(request.files().keySet()),
                "SIMULATED draft merge request. This URL is not a real GitLab merge request and it is never merged."
        );
        recorded.add(mergeRequest);
        return mergeRequest;
    }

    @Override
    public List<DraftMergeRequest> recordedDrafts() {
        return List.copyOf(new ArrayList<>(recorded));
    }
}
