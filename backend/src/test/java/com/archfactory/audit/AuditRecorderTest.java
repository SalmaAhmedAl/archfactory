package com.archfactory.audit;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AuditRecorderTest {

    @Test
    void sha256MatchesTheKnownVector() {
        assertThat(Sha256Hex.ofNullable("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(Sha256Hex.ofNullable(null)).isNull();
    }

    @Test
    void recordStoresHashesRatherThanPromptText() {
        String prompt = "super-secret-prompt";
        String output = "model-output-text";
        AuditRecord record = AuditRecorder.toRecord(AuditCommand.of(
                "review", "REVIEW_SCORE", "demo.architect", "target-1", "fake-model",
                prompt, output, "SUCCESS"));

        assertThat(record.inputSha256()).isEqualTo(Sha256Hex.ofNullable(prompt));
        assertThat(record.outputSha256()).isEqualTo(Sha256Hex.ofNullable(output));
        assertThat(record.inputSha256()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(record.toString()).doesNotContain(prompt).doesNotContain(output);
        assertThat(record.timestamp().getOffset().getTotalSeconds()).isZero();
    }

    @Test
    void auditEventHasNoRawTextField() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/archfactory/audit/AuditEvent.java"));
        String store = Files.readString(Path.of("src/main/java/com/archfactory/audit/AuditEventStore.java"));
        assertThat(source).contains("inputSha256").doesNotContain("inputText").doesNotContain("prompt");
        assertThat(store).contains("persist").doesNotContain("remove(").doesNotContain("merge(");
        assertThat(store).doesNotContain("createQuery(\"delete").doesNotContain("createQuery(\"update");
    }
}
