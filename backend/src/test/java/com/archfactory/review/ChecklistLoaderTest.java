package com.archfactory.review;

import com.archfactory.support.ClasspathText;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChecklistLoaderTest {

    @Test
    void loadsThePlaceholderChecklist() {
        String raw = ClasspathText.read(ChecklistLoader.RESOURCE);
        ChecklistDocument checklist = new ChecklistLoader(new ObjectMapper()).load();

        assertThat(raw).contains("TEMPORARY PLACEHOLDER");
        assertThat(checklist.id()).isEqualTo("default-adr-checklist");
        assertThat(checklist.version()).contains("placeholder");
        assertThat(checklist.items()).extracting(ChecklistDocument.ChecklistItem::id)
                .containsExactly("context", "alternatives", "tradeoffs", "security", "nfrs");
        assertThat(checklist.items()).allSatisfy(item -> {
            assertThat(item.title()).isNotBlank();
            assertThat(item.description()).isNotBlank();
            assertThat(item.scoringGuidance()).isNotBlank();
        });
        assertThat(checklist.forPrompt()).contains("id=security");
    }
}
