package com.archfactory.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewResponseValidatorTest {

    private ChecklistDocument checklist;
    private ReviewResponseValidator validator;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        checklist = new ChecklistLoader(mapper).load();
        validator = new ReviewResponseValidator(mapper);
    }

    @Test
    void parsesFencedJsonAndKeepsChecklistOrder() {
        ReviewResponseValidator.Outcome outcome = validator.parse("```json\n" + validJson() + "\n```", checklist);
        assertThat(outcome.ok()).isTrue();
        assertThat(outcome.score().items()).extracting(ReviewModels.ItemScore::itemId)
                .containsExactly("context", "alternatives", "tradeoffs", "security", "nfrs");
        assertThat(outcome.score().items().get(3).title()).isEqualTo("Security");
        assertThat(outcome.score().overallScore()).isEqualTo(2.4);
    }

    @Test
    void computesOverallWhenTheModelOmitsIt() {
        String json = validJson().replace("\"overallScore\": 2.4,", "");
        ReviewResponseValidator.Outcome outcome = validator.parse(json, checklist);
        assertThat(outcome.ok()).isTrue();
        assertThat(outcome.score().overallScore()).isEqualTo(2.4);
    }

    @Test
    void rejectsMalformedScoresMissingItemsAndUnsafeText() {
        assertThat(validator.parse("not json", checklist).ok()).isFalse();
        assertThat(validator.parse(validJson().replace("\"score\": 1", "\"score\": 9"), checklist).errorText())
                .contains("score must be an integer");
        assertThat(validator.parse(validJson().replace("\"score\": 4", "\"score\": 4.5"), checklist).ok()).isFalse();
        String missing = validJson().replaceAll("\\{\"itemId\": \"security\".*?\\},", "");
        assertThat(validator.parse(missing, checklist).errorText()).contains("missing checklist item security");
        String html = validJson().replace("Problem and constraints are stated.", "<script>alert(1)</script>");
        assertThat(validator.parse(html, checklist).ok()).isFalse();
        String url = validJson().replace("Problem and constraints are stated.", "See https://example.test/secret");
        assertThat(validator.parse(url, checklist).ok()).isFalse();
    }

    private String validJson() {
        return """
                {
                  "summary": "Context is usable. Security and non-functional requirements are thin.",
                  "overallScore": 2.4,
                  "items": [
                    {"itemId": "context", "score": 4, "comment": "Problem and constraints are stated."},
                    {"itemId": "alternatives", "score": 3, "comment": "Three options are named with reasons."},
                    {"itemId": "tradeoffs", "score": 3, "comment": "Staleness is weighed against ledger load."},
                    {"itemId": "security", "score": 1, "comment": "Security is deferred and tenant isolation is missing."},
                    {"itemId": "nfrs", "score": 1, "comment": "No numeric latency or freshness target."}
                  ]
                }
                """;
    }
}
