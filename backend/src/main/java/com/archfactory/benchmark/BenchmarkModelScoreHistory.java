package com.archfactory.benchmark;

import com.archfactory.ai.ModelScoreHistory;
import com.archfactory.ai.ModelScoreSample;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BenchmarkModelScoreHistory implements ModelScoreHistory {

    private final BenchmarkResultRepository results;

    public BenchmarkModelScoreHistory(BenchmarkResultRepository results) {
        this.results = results;
    }

    @Override
    public List<ModelScoreSample> recent(String taskType, int limit) {
        int capped = Math.min(Math.max(limit, 1), 100);
        return results.findTop100ByTaskTypeOrderByCreatedAtDesc(taskType).stream()
                .limit(capped)
                .map(row -> new ModelScoreSample(
                        row.getProviderId(),
                        row.getModelName(),
                        row.getOverallScore(),
                        Boolean.TRUE.equals(row.getSchemaValid()),
                        row.getErrorCount(),
                        row.getLatencyMs()))
                .toList();
    }
}
