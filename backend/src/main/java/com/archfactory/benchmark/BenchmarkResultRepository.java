package com.archfactory.benchmark;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BenchmarkResultRepository extends JpaRepository<BenchmarkResult, UUID> {

    List<BenchmarkResult> findByBenchmarkRunIdOrderByCreatedAtAsc(UUID benchmarkRunId);

    List<BenchmarkResult> findTop100ByTaskTypeOrderByCreatedAtDesc(String taskType);

    List<BenchmarkResult> findBySubjectOrderByCreatedAtAsc(String subject);
}
