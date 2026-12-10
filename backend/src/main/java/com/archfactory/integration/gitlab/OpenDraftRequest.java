package com.archfactory.integration.gitlab;

import java.util.Map;

public record OpenDraftRequest(
        String branch,
        String title,
        String description,
        Map<String, String> files
) {
}
