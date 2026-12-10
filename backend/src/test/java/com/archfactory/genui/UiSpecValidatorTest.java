package com.archfactory.genui;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UiSpecValidatorTest {

    private UiSpecValidator validator;

    @BeforeEach
    void setUp() {
        validator = new UiSpecValidator(new ObjectMapper());
    }

    @Test
    void acceptsASpecInsideAMarkdownFence() {
        UiSpecValidator.Result result = validator.validate("```json\n" + validSpec() + "\n```");
        assertThat(result.valid()).isTrue();
        assertThat(result.json()).contains("\"kpiCard\"");
    }

    @Test
    void rejectsUnknownComponentTypes() {
        String raw = validSpec().replace("kpiCard", "htmlBlock");
        UiSpecValidator.Result result = validator.validate(raw);
        assertThat(result.valid()).isFalse();
        assertThat(result.errorText()).isNotBlank();
    }

    @Test
    void rejectsScriptsHtmlAndUrls() {
        assertThat(validator.validate(withProp("\"label\": \"<script>alert(1)</script>\"")).valid()).isFalse();
        assertThat(validator.validate(withProp("\"label\": \"<b>bold</b>\"")).valid()).isFalse();
        assertThat(validator.validate(withProp("\"label\": \"See https://evil.example/phish\"")).valid()).isFalse();
        assertThat(validator.validate(withProp("\"label\": \"javascript:alert(1)\"")).valid()).isFalse();
    }

    @Test
    void rejectsDuplicateIds() {
        String raw = """
                {
                  "title": "Dupes",
                  "layout": "stack",
                  "components": [
                    {"id": "same", "type": "textBlock", "title": "One"},
                    {"id": "same", "type": "textBlock", "title": "Two"}
                  ]
                }
                """;
        assertThat(validator.validate(raw).errorText()).contains("duplicate component id same");
    }

    private static String withProp(String prop) {
        return """
                {
                  "title": "Unsafe",
                  "layout": "stack",
                  "components": [
                    {"id": "card", "type": "kpiCard", "title": "Open", "props": { %s }}
                  ]
                }
                """.formatted(prop);
    }

    private static String validSpec() {
        return """
                {
                  "title": "ADR board",
                  "description": "Scores by team",
                  "layout": "grid",
                  "components": [
                    {"id": "openReviews", "type": "kpiCard", "title": "Open reviews", "bind": "kpis", "props": {"label": "Open", "value": "12"}}
                  ]
                }
                """;
    }
}
