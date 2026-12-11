package com.archfactory.ai;

import java.util.List;

/**
 * Recent benchmark rows the adaptive router may read. Implementations must not return prompt text.
 */
public interface ModelScoreHistory {

    List<ModelScoreSample> recent(String taskType, int limit);

    static ModelScoreHistory empty() {
        return (taskType, limit) -> List.of();
    }
}
