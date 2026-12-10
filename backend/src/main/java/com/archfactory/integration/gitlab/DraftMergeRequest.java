package com.archfactory.integration.gitlab;

import java.util.List;

public record DraftMergeRequest(
        String url,
        String branch,
        String title,
        boolean draft,
        boolean merged,
        List<String> files,
        String label
) {
}
