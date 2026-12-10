package com.archfactory.factory;

import com.archfactory.integration.ado.WorkItem;

public final class FactoryPrompts {

    private FactoryPrompts() {
    }

    public static String plan(WorkItem item) {
        return """
                You are ArchFactory. Write a short implementation plan in markdown for this synthetic fintech work item.
                Include steps, risks, and tests. Do not invent real customer data, secrets, or production hostnames.
                Do not include HTML or URLs.
                Work item:
                {{ITEM}}
                """.replace("{{ITEM}}", item.forPrompt());
    }

    public static String code(WorkItem item, String plan) {
        return """
                Write one Java 17 Spring Boot controller skeleton for this work item.
                Package: com.archfactory.generated
                One public class. In-memory sample data only. No external HTTP calls. No secrets.
                Return only the Java source, no markdown fence.
                Work item:
                {{ITEM}}
                Plan:
                {{PLAN}}
                """.replace("{{ITEM}}", item.forPrompt()).replace("{{PLAN}}", clip(plan));
    }

    public static String adr(WorkItem item, String plan, String template) {
        return """
                Fill the ADR template from the work item and plan.
                Keep every heading. This is a DRAFT, not an accepted decision.
                If security or measurable non-functional requirements are not in the work item, say they are missing.
                Do not invent a human approval. Plain markdown only. No HTML and no URLs.
                Template:
                {{TEMPLATE}}
                Work item:
                {{ITEM}}
                Plan:
                {{PLAN}}
                """
                .replace("{{TEMPLATE}}", template)
                .replace("{{ITEM}}", item.forPrompt())
                .replace("{{PLAN}}", clip(plan));
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }
}
