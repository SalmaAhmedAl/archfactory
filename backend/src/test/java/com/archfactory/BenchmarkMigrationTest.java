package com.archfactory;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BenchmarkMigrationTest {

    @Test
    void metricsMigrationDoesNotRewriteTheAuditLog() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V2__factory_metrics_and_benchmark.sql"));
        assertThat(sql).contains("benchmark_run").contains("benchmark_result").contains("factory_run");
        assertThat(sql.toLowerCase()).doesNotContain("update audit_event").doesNotContain("delete from audit_event");
        assertThat(sql).doesNotContain("DROP TRIGGER");
        String baseline = Files.readString(Path.of("src/main/resources/db/migration/V1__init.sql"));
        assertThat(baseline).contains("BEFORE UPDATE ON audit_event");
    }
}
