package com.archfactory.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

public final class UnsafeText {

    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)(<\\s*/?\\s*[a-z][^>]{0,80}>|javascript:|data:text|data:image|https?://|\\bwww\\.|\\son[a-z]{3,}\\s*=)");

    private static final Set<String> FORBIDDEN_KEYS = Set.of(
            "innerhtml", "outerhtml", "href", "src", "script", "onclick", "onerror", "onload", "style");

    private UnsafeText() {
    }

    public static Optional<String> problem(String value) {
        if (value == null || value.isEmpty()) {
            return Optional.empty();
        }
        if (value.indexOf('\u0000') >= 0 || UNSAFE.matcher(value).find()) {
            return Optional.of("plain text only; HTML, scripts, and URLs are not allowed");
        }
        return Optional.empty();
    }

    public static List<String> findProblems(JsonNode node) {
        List<String> errors = new ArrayList<>();
        walk(node, "$", 0, errors, new AtomicInteger());
        return errors;
    }

    private static void walk(JsonNode node, String path, int depth, List<String> errors, AtomicInteger count) {
        if (errors.size() > 30 || count.incrementAndGet() > 400) {
            errors.add("payload is too large to accept");
            return;
        }
        if (depth > 8) {
            errors.add(path + " is nested too deeply");
            return;
        }
        if (node == null || node.isNull() || node.isNumber() || node.isBoolean()) {
            return;
        }
        if (node.isTextual()) {
            if (node.asText().length() > 2000) {
                errors.add(path + " is too long");
            }
            problem(node.asText()).ifPresent(message -> errors.add(path + ": " + message));
            return;
        }
        if (node.isArray()) {
            if (node.size() > 24) {
                errors.add(path + " has too many items");
            }
            for (int i = 0; i < node.size() && i < 24; i++) {
                walk(node.get(i), path + "[" + i + "]", depth + 1, errors, count);
            }
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> {
                String name = entry.getKey();
                if (FORBIDDEN_KEYS.contains(name.toLowerCase(Locale.ROOT))) {
                    errors.add(path + "." + name + " is not an allowed field");
                }
                walk(entry.getValue(), path + "." + name, depth + 1, errors, count);
            });
        }
    }
}
