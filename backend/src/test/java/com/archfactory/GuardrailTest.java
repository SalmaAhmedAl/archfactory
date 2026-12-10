package com.archfactory;

import com.archfactory.support.ClasspathText;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GuardrailTest {

    @Test
    void migrationIsAppendOnlyAndEnablesPgvector() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V1__init.sql"));
        assertThat(sql).contains("CREATE EXTENSION IF NOT EXISTS vector");
        assertThat(sql).contains("vector(768)");
        assertThat(sql).contains("BEFORE UPDATE ON audit_event");
        assertThat(sql).contains("BEFORE DELETE ON audit_event");
        assertThat(sql).contains("BEFORE TRUNCATE ON audit_event");
        assertThat(sql).contains("append-only");
    }

    @Test
    void shippedPlaceholdersAreMarked() {
        assertThat(ClasspathText.read("checklists/default-adr-checklist.json")).contains("TEMPORARY PLACEHOLDER");
        assertThat(ClasspathText.read("templates/adr-template.md")).contains("TEMPORARY PLACEHOLDER");
        String sample = ClasspathText.read("sample-adrs/ADR-0001-payment-status-caching.md");
        assertThat(sample).contains("handled later");
        assertThat(sample).contains("should be fast");
    }

    @Test
    void onlyTheOllamaGatewayTalksToAModel() throws Exception {
        List<String> chatClient = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(Path.of("src/main/java"))) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".java")).toList()) {
                String text = Files.readString(path);
                String normalized = path.toString().replace('\\', '/');
                if (text.contains("ChatClient") || text.contains("OllamaChatModel")) {
                    chatClient.add(normalized);
                }
                assertThat(text.toLowerCase()).doesNotContain("api.openai.com")
                        .doesNotContain("anthropic")
                        .doesNotContain("generativelanguage");
            }
        }
        assertThat(chatClient).allMatch(path ->
                path.endsWith("ai/OllamaAiGateway.java") || path.endsWith("config/AiConfiguration.java"));
        assertThat(Files.readString(Path.of("pom.xml"))).doesNotContain("openai").doesNotContain("anthropic");
    }

    @Test
    void realIntegrationClientsAreNonCallingStubs() throws Exception {
        String gitlab = Files.readString(Path.of("src/main/java/com/archfactory/integration/gitlab/RestGitLabClient.java"));
        String ado = Files.readString(Path.of("src/main/java/com/archfactory/integration/ado/RestAdoWorkItemClient.java"));
        String actor = Files.readString(Path.of("src/main/java/com/archfactory/web/DemoActorResolver.java"));
        assertThat(gitlab).contains("TODO(real-integration)").contains("Never call");
        assertThat(ado).contains("TODO(real-integration)").contains("read-only");
        assertThat(actor).contains("TODO(real-integration)").contains("OIDC");
        assertThat(gitlab).doesNotContain("RestClient").doesNotContain("HttpClient").doesNotContain("HttpURLConnection");
        assertThat(ado).doesNotContain("RestClient").doesNotContain("HttpClient").doesNotContain("HttpURLConnection");
    }
}
