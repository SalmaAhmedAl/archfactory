package com.archfactory.config;

import com.archfactory.ai.AiGateway;
import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.ai.CompatibleHttpGateway;
import com.archfactory.ai.ConfiguredProvider;
import com.archfactory.ai.JdkExternalHttpTransport;
import com.archfactory.ai.ModelScoreHistory;
import com.archfactory.ai.OllamaAiGateway;
import com.archfactory.ai.RoutingAiGateway;
import com.archfactory.audit.AuditSink;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class AiConfiguration {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }

    @Bean
    RoutingAiGateway routingAiGateway(
            ChatClient chatClient,
            AuditSink auditSink,
            ArchFactoryProperties properties,
            ObjectMapper objectMapper,
            ModelScoreHistory history
    ) {
        OllamaAiGateway ollama = new OllamaAiGateway(chatClient, properties);
        CompatibleHttpGateway http = new CompatibleHttpGateway(new JdkExternalHttpTransport(), objectMapper);
        List<ConfiguredProvider> providers = providers(properties);
        return new RoutingAiGateway(
                providers,
                providers.get(0),
                properties.getAi().isAllowExternalProviders(),
                properties.getAi().getRoutingMode(),
                ollama,
                http,
                history,
                auditSink);
    }

    @Bean
    AiGateway aiGateway(RoutingAiGateway router, AuditSink auditSink, ArchFactoryProperties properties) {
        // AuditingAiGateway records every model call. RoutingAiGateway is the only selector.
        // OllamaAiGateway remains the only ChatClient caller, inside the router.
        return new AuditingAiGateway(router, auditSink, properties.getAi().getModel());
    }

    static List<ConfiguredProvider> providers(ArchFactoryProperties properties) {
        List<ConfiguredProvider> configured = new ArrayList<>();
        for (ArchFactoryProperties.Provider provider : properties.getAi().getProviders()) {
            if (provider.getId() == null || provider.getId().isBlank()) {
                continue;
            }
            String model = provider.getModel() == null || provider.getModel().isBlank()
                    ? properties.getAi().getModel()
                    : provider.getModel();
            String kind = provider.getKind() == null || provider.getKind().isBlank() ? "ollama" : provider.getKind();
            boolean local = "ollama".equalsIgnoreCase(kind);
            String baseUrl = provider.getBaseUrl() == null || provider.getBaseUrl().isBlank()
                    ? properties.getAi().getOllamaBaseUrl()
                    : provider.getBaseUrl();
            configured.add(new ConfiguredProvider(
                    provider.getId().trim(),
                    local ? "ollama" : "compatible-http",
                    model,
                    baseUrl,
                    provider.getApiKey(),
                    local,
                    provider.isApproved()));
        }
        if (configured.isEmpty()) {
            configured.add(new ConfiguredProvider(
                    "ollama-default",
                    "ollama",
                    properties.getAi().getModel(),
                    properties.getAi().getOllamaBaseUrl(),
                    "",
                    true,
                    true));
        }
        return List.copyOf(configured);
    }

    @Bean
    @ConditionalOnMissingBean(ModelScoreHistory.class)
    ModelScoreHistory modelScoreHistory() {
        return ModelScoreHistory.empty();
    }
}
