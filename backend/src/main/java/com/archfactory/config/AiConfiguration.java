package com.archfactory.config;

import com.archfactory.ai.AiGateway;
import com.archfactory.ai.AuditingAiGateway;
import com.archfactory.ai.OllamaAiGateway;
import com.archfactory.audit.AuditSink;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfiguration {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }

    @Bean
    AiGateway aiGateway(ChatClient chatClient, AuditSink auditSink, ArchFactoryProperties properties) {
        // AuditingAiGateway records every model call. OllamaAiGateway is the only delegate that talks to the model.
        return new AuditingAiGateway(new OllamaAiGateway(chatClient, properties), auditSink, properties.getAi().getModel());
    }
}
