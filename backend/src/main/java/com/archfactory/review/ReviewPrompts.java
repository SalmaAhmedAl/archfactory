package com.archfactory.review;

public final class ReviewPrompts {

    private ReviewPrompts() {
    }

    public static String initial(ChecklistDocument checklist, String markdown) {
        return """
                You are ArchFactory's architecture reviewer for a fintech platform.
                Score the ADR against every checklist item.
                Return ONLY a JSON object with this shape and no markdown:
                {"summary":"...","overallScore":0,"items":[{"itemId":"...","score":0,"comment":"..."}]}
                Rules:
                - score is an integer from 0 to 5
                - include exactly one item for every checklist id
                - comments and summary are plain text with no HTML and no URLs
                - overallScore is a number from 0 to 5
                - follow the scoring guidance strictly
                Checklist:
                {{CHECKLIST}}
                ADR:
                {{ADR}}
                """
                .replace("{{CHECKLIST}}", checklist.forPrompt())
                .replace("{{ADR}}", markdown);
    }

    public static String repair(ChecklistDocument checklist, String markdown, String previous, String errors) {
        return """
                Your previous score JSON was rejected.
                Errors:
                {{ERRORS}}
                Previous response:
                {{PREVIOUS}}
                Return ONLY corrected JSON. Same rules: integer scores 0-5, every checklist id once, plain text, no HTML, no URLs.
                Checklist:
                {{CHECKLIST}}
                ADR:
                {{ADR}}
                """
                .replace("{{ERRORS}}", errors)
                .replace("{{PREVIOUS}}", clip(previous))
                .replace("{{CHECKLIST}}", checklist.forPrompt())
                .replace("{{ADR}}", markdown);
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 2000 ? value : value.substring(0, 2000);
    }
}
