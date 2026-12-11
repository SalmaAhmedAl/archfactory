package com.archfactory.factory;

import com.archfactory.config.ArchFactoryProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AutomatedFactoryConfiguration {

    @Bean
    AutomatedFactoryPipeline automatedFactoryPipeline(
            com.archfactory.integration.ado.AdoWorkItemClient ado,
            com.archfactory.ai.AiGateway aiGateway,
            com.archfactory.integration.gitlab.GitLabClient gitLab,
            com.archfactory.audit.AuditSink auditSink,
            AdrTemplateLoader templates,
            com.archfactory.review.ReviewService reviews
    ) {
        return new AutomatedFactoryPipeline(ado, aiGateway, gitLab, auditSink, templates, reviews);
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean(FactoryBenchmarkSink.class)
    FactoryBenchmarkSink noopFactoryBenchmarkSink() {
        return sample -> {
        };
    }

    @Bean
    WebhookGate webhookGate(ArchFactoryProperties properties, com.archfactory.audit.AuditSink auditSink) {
        return new WebhookGate(properties, auditSink);
    }
}
