package com.archfactory.ai;

import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.ArchFactoryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/**
 * The only class in ArchFactory that invokes the model. It talks to a local Ollama server through Spring AI.
 * Do not add another model client beside this one.
 */
public class OllamaAiGateway implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(OllamaAiGateway.class);

    private final ChatClient chatClient;
    private final String model;

    public OllamaAiGateway(ChatClient chatClient, ArchFactoryProperties properties) {
        this.chatClient = chatClient;
        this.model = properties.getAi().getModel();
    }

    @Override
    public String complete(AiCall call) {
        OllamaChatOptions.Builder options = OllamaChatOptions.builder()
                .model(model)
                .temperature(call.json() ? 0.1 : 0.2)
                .numPredict(2048)
                .keepAlive("10m");
        if (call.json()) {
            options.format("json");
        }
        try {
            String content = chatClient.prompt()
                    .options(options.build())
                    .user(call.prompt())
                    .call()
                    .content();
            if (content == null || content.isBlank()) {
                throw ArchFactoryException.badGateway("The local model returned an empty response");
            }
            return content;
        } catch (ArchFactoryException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // The exception text can echo the prompt. Log only the type.
            log.warn("Ollama call failed ({})", ex.getClass().getName());
            throw ArchFactoryException.unavailable(
                    "Local Ollama model is unavailable. Check that Ollama is running and that " + model + " is pulled.");
        }
    }
}
