package com.archfactory.genui;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiGateway;
import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class GenUiService {

    private final UiSpecValidator validator;
    private final AiGateway aiGateway;
    private final UiSpecRepository specs;
    private final AuditSink auditSink;
    private final ArchFactoryProperties properties;
    private final ObjectMapper objectMapper;

    public GenUiService(
            UiSpecValidator validator,
            AiGateway aiGateway,
            UiSpecRepository specs,
            AuditSink auditSink,
            ArchFactoryProperties properties,
            ObjectMapper objectMapper
    ) {
        this.validator = validator;
        this.aiGateway = aiGateway;
        this.specs = specs;
        this.auditSink = auditSink;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public GenUiModels.SpecView generate(String description, String actor) {
        String prompt = GenUiPrompts.initial(validator.schemaText(), description.trim());
        String json = completeValid("GENUI_SPEC", actor, null, prompt, description.trim());
        UiSpecEntity saved = specs.save(UiSpecEntity.pending(
                null, 1, description.trim(), json, properties.getAi().getModel(), actor));
        auditPersisted(actor, saved, description, json);
        return toView(saved);
    }

    public GenUiModels.SpecView refine(UUID id, String instruction, String actor) {
        UiSpecEntity current = specs.findById(id)
                .orElseThrow(() -> ArchFactoryException.notFound("UI spec not found"));
        String prompt = GenUiPrompts.refine(validator.schemaText(), current.getSpecJson(), instruction.trim());
        String json = completeValid("GENUI_REFINE", actor, current.getId().toString(), prompt, instruction.trim());
        int nextVersion = specs.findMaxVersion(current.getLineageId()) + 1;
        UiSpecEntity saved = specs.save(UiSpecEntity.pending(
                current.getLineageId(),
                nextVersion,
                instruction.trim(),
                json,
                properties.getAi().getModel(),
                actor));
        auditPersisted(actor, saved, instruction, json);
        return toView(saved);
    }

    public GenUiModels.SpecView get(UUID id) {
        return toView(specs.findById(id).orElseThrow(() -> ArchFactoryException.notFound("UI spec not found")));
    }

    public List<GenUiModels.SpecView> versions(UUID id) {
        UiSpecEntity current = specs.findById(id)
                .orElseThrow(() -> ArchFactoryException.notFound("UI spec not found"));
        return specs.findByLineageIdOrderByVersionAsc(current.getLineageId()).stream().map(this::toView).toList();
    }

    public List<GenUiModels.SpecView> list() {
        return specs.findLatestPerLineage().stream().map(this::toView).toList();
    }

    private String completeValid(String action, String actor, String targetId, String firstPrompt, String description) {
        String prompt = firstPrompt;
        UiSpecValidator.Result result = null;
        String lastRaw = "";
        for (int attempt = 0; attempt < 3; attempt++) {
            String attemptAction = attempt == 0 ? action : action + "_RETRY";
            lastRaw = aiGateway.complete(new AiCall("genui", attemptAction, actor, targetId, prompt, true));
            result = validator.validate(lastRaw);
            if (result.valid()) {
                return result.json();
            }
            prompt = GenUiPrompts.repair(validator.schemaText(), description, lastRaw, result.errorText());
        }
        String errors = result == null ? "empty model response" : result.errorText();
        throw ArchFactoryException.badGateway("The local model did not return a valid UI spec. " + errors);
    }

    private void auditPersisted(String actor, UiSpecEntity saved, String input, String json) {
        auditSink.append(AuditCommand.of(
                "genui",
                "GENUI_PERSISTED",
                actor,
                saved.getId().toString(),
                properties.getAi().getModel(),
                input,
                json,
                "SUCCESS"));
    }

    private GenUiModels.SpecView toView(UiSpecEntity entity) {
        try {
            JsonNode spec = objectMapper.readTree(entity.getSpecJson());
            return new GenUiModels.SpecView(
                    entity.getId(),
                    entity.getLineageId(),
                    entity.getVersion(),
                    entity.getPrompt(),
                    spec,
                    entity.getStatus(),
                    entity.getModelName(),
                    entity.getCreatedBy(),
                    entity.getCreatedAt());
        } catch (Exception ex) {
            throw ArchFactoryException.badGateway("Stored UI spec could not be read");
        }
    }
}
