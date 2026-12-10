package com.archfactory.genui;

import com.archfactory.support.ClasspathText;
import com.archfactory.support.JsonPayloads;
import com.archfactory.support.UnsafeText;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class UiSpecValidator {

    static final String SCHEMA_RESOURCE = "schemas/ui-spec.schema.json";

    private final ObjectMapper objectMapper;
    private final JsonSchema schema;
    private final String schemaText;

    public UiSpecValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.schemaText = ClasspathText.read(SCHEMA_RESOURCE);
        try {
            JsonNode schemaNode = objectMapper.readTree(schemaText);
            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
            this.schema = factory.getSchema(schemaNode);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot load UI spec schema", ex);
        }
    }

    public String schemaText() {
        return schemaText;
    }

    public Result validate(String raw) {
        JsonNode node;
        try {
            node = objectMapper.readTree(JsonPayloads.extract(raw));
        } catch (Exception ex) {
            return Result.invalid(List.of("Response is not valid JSON"));
        }
        if (node == null || !node.isObject()) {
            return Result.invalid(List.of("Response is not a JSON object"));
        }
        List<String> errors = new ArrayList<>();
        for (ValidationMessage message : schema.validate(node)) {
            errors.add(message.getMessage());
        }
        errors.addAll(UnsafeText.findProblems(node));
        errors.addAll(duplicateIds(node));
        if (!errors.isEmpty()) {
            return Result.invalid(List.copyOf(errors));
        }
        try {
            return Result.ok(objectMapper.writeValueAsString(node));
        } catch (Exception ex) {
            return Result.invalid(List.of("Spec could not be stored"));
        }
    }

    private static List<String> duplicateIds(JsonNode node) {
        JsonNode components = node.get("components");
        if (components == null || !components.isArray()) {
            return List.of();
        }
        Set<String> seen = new HashSet<>();
        List<String> errors = new ArrayList<>();
        for (JsonNode component : components) {
            String id = component.path("id").asText("");
            if (!id.isEmpty() && !seen.add(id)) {
                errors.add("duplicate component id " + id);
            }
        }
        return errors;
    }

    public record Result(String json, List<String> errors) {
        public static Result ok(String json) {
            return new Result(json, List.of());
        }

        public static Result invalid(List<String> errors) {
            return new Result(null, errors);
        }

        public boolean valid() {
            return json != null;
        }

        public String errorText() {
            return String.join("; ", errors);
        }
    }
}
