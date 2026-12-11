package com.archfactory.ai;

import com.archfactory.web.ArchFactoryException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Talks to an approved HTTP provider that accepts chat-completions JSON.
 * The router calls this only after the external-provider gate has passed.
 * Base URLs come from configuration. This class does not use Spring AI.
 */
public class CompatibleHttpGateway {

    private static final Logger log = LoggerFactory.getLogger(CompatibleHttpGateway.class);

    private final ExternalHttpTransport transport;
    private final ObjectMapper objectMapper;

    public CompatibleHttpGateway(ExternalHttpTransport transport, ObjectMapper objectMapper) {
        this.transport = transport;
        this.objectMapper = objectMapper;
    }

    public AiCompletion completeMeasured(AiCall call, ConfiguredProvider provider) {
        if (provider.apiKey() == null || provider.apiKey().isBlank()) {
            throw ArchFactoryException.badGateway("Approved external provider " + provider.id() + " has no API key configured");
        }
        long started = System.nanoTime();
        String url = chatUrl(provider.baseUrl());
        try {
            String body = objectMapper.writeValueAsString(payload(call, provider.model()));
            String raw = transport.post(url, provider.apiKey(), body);
            long latency = Math.max(0, (System.nanoTime() - started) / 1_000_000L);
            return parse(raw, provider, latency, call.prompt());
        } catch (ArchFactoryException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("External provider call failed ({})", ex.getClass().getName());
            throw ArchFactoryException.unavailable("The approved external provider is unavailable");
        } catch (Exception ex) {
            log.warn("External provider call failed ({})", ex.getClass().getName());
            throw ArchFactoryException.unavailable("The approved external provider is unavailable");
        }
    }

    private Map<String, Object> payload(AiCall call, String model) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", call.json() ? 0.1 : 0.2);
        body.put("messages", List.of(Map.of("role", "user", "content", call.prompt())));
        return body;
    }

    private AiCompletion parse(String raw, ConfiguredProvider provider, long latency, String prompt) throws Exception {
        JsonNode root = objectMapper.readTree(raw);
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            throw ArchFactoryException.badGateway("The external provider returned an empty response");
        }
        JsonNode usage = root.path("usage");
        if (!usage.isObject() || usage.path("total_tokens").isMissingNode()) {
            return AiCompletion.estimated(
                    content,
                    provider.id(),
                    provider.model(),
                    false,
                    latency,
                    TokenEstimates.of(prompt),
                    TokenEstimates.of(content));
        }
        int promptTokens = usage.path("prompt_tokens").asInt(TokenEstimates.of(prompt));
        int completionTokens = usage.path("completion_tokens").asInt(TokenEstimates.of(content));
        int total = usage.path("total_tokens").asInt(promptTokens + completionTokens);
        boolean estimated = usage.path("prompt_tokens").isMissingNode() || usage.path("completion_tokens").isMissingNode();
        return new AiCompletion(
                content,
                provider.id(),
                provider.model(),
                false,
                latency,
                promptTokens,
                completionTokens,
                total,
                estimated,
                "explicit",
                null);
    }

    static String chatUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw ArchFactoryException.badRequest("External provider base URL is empty");
        }
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        if (trimmed.endsWith("/chat/completions")) {
            return trimmed;
        }
        return trimmed + "/chat/completions";
    }
}
