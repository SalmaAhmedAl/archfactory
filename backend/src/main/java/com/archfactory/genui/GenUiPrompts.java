package com.archfactory.genui;

public final class GenUiPrompts {

    private GenUiPrompts() {
    }

    public static String initial(String schema, String description) {
        return """
                You design a single screen for ArchFactory, a fintech architecture workspace.
                Turn the description into a JSON UI spec and return ONLY that JSON object.
                Allowed component types: kpiCard, table, barChart, pieChart, filter, form, textBlock.
                Allowed layouts: stack, grid, split.
                Optional bind values: kpis, reviewTable, scoreBars, statusPie, statusFilter, decisionForm, narrative.
                props may contain plain text, numbers, and arrays of those. No HTML, no scripts, no URLs.
                Use sample-looking synthetic figures only. Do not invent real customers.
                Schema:
                {{SCHEMA}}
                Description:
                {{DESCRIPTION}}
                """
                .replace("{{SCHEMA}}", schema)
                .replace("{{DESCRIPTION}}", description);
    }

    public static String repair(String schema, String description, String previous, String errors) {
        return """
                The UI spec was rejected.
                Errors:
                {{ERRORS}}
                Previous response:
                {{PREVIOUS}}
                Return ONLY a corrected JSON object that matches the schema. No HTML, no scripts, no URLs.
                Schema:
                {{SCHEMA}}
                Description:
                {{DESCRIPTION}}
                """
                .replace("{{ERRORS}}", errors)
                .replace("{{PREVIOUS}}", clip(previous))
                .replace("{{SCHEMA}}", schema)
                .replace("{{DESCRIPTION}}", description);
    }

    public static String refine(String schema, String currentSpec, String instruction) {
        return """
                Revise the current UI spec to follow the instruction.
                Keep the same JSON schema. Return ONLY the new JSON object.
                No HTML, no scripts, no URLs.
                Schema:
                {{SCHEMA}}
                Current spec:
                {{CURRENT}}
                Instruction:
                {{INSTRUCTION}}
                """
                .replace("{{SCHEMA}}", schema)
                .replace("{{CURRENT}}", clip(currentSpec))
                .replace("{{INSTRUCTION}}", instruction);
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }
}
