package com.archfactory.ai;

import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.ArchFactoryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/**
 * Local Ollama path. This is the only class that uses Spring AI {@code ChatClient}.
 * The router selects a model and then calls this class. It does not open an external provider.
 */
public class OllamaAiGateway implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(OllamaAiGateway.class);

    private final ChatClient chatClient;
    private final String defaultModel;

    public OllamaAiGateway(ChatClient chatClient, ArchFactoryProperties properties) {
        this.chatClient = chatClient;
        this.defaultModel = properties.getAi().getModel();
    }

    @Override
    public String complete(AiCall call) {
        return completeMeasured(call).content();
    }

    @Override
    public AiCompletion completeMeasured(AiCall call) {
        String model = call.modelId() == null || call.modelId().isBlank() || "auto".equalsIgnoreCase(call.modelId())
                ? defaultModel
                : call.modelId();
        OllamaChatOptions.Builder options = OllamaChatOptions.builder()
                .model(model)
                .temperature(call.json() ? 0.1 : 0.2)
                .numPredict(2048)
                .keepAlive("10m");
        if (call.json()) {
            options.format("json");
        }
        long started = System.nanoTime();
        try {
            ChatResponse response = chatClient.prompt()
                    .options(options.build())
                    .user(call.prompt())
                    .call()
                    .chatResponse();
            String content = text(response);
            if (content == null || content.isBlank()) {
                throw ArchFactoryException.badGateway("The local model returned an empty response");
            }
            long latency = Math.max(0, (System.nanoTime() - started) / 1_000_000L);
            Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
            return fromUsage(content, model, latency, call.prompt(), usage);
        } catch (ArchFactoryException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Ollama call failed ({})", ex.getClass().getName());
            throw ArchFactoryException.unavailable(
                    "Local Ollama model is unavailable. Check that Ollama is running and that " + model + " is pulled.");
        }
    }

    private static String text(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    private static AiCompletion fromUsage(String content, String model, long latency, String prompt, Usage usage) {
        Integer promptTokens = usage == null ? null : usage.getPromptTokens();
        Integer completionTokens = usage == null ? null : usage.getCompletionTokens();
        if (promptTokens == null || completionTokens == null || (promptTokens == 0 && completionTokens == 0)) {
            return AiCompletion.estimated(
                    content,
                    "ollama",
                    model,
                    true,
                    latency,
                    TokenEstimates.of(prompt),
                    TokenEstimates.of(content));
        }
        int total = usage.getTotalTokens() == null ? promptTokens + completionTokens : usage.getTotalTokens();
        return new AiCompletion(content, "ollama", model, true, latency, promptTokens, completionTokens, total, false, "default", null);
    }
}
