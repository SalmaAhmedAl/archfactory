package com.archfactory.config;

import com.archfactory.integration.ado.AdoWorkItemClient;
import com.archfactory.integration.ado.MockAdoWorkItemClient;
import com.archfactory.integration.ado.RestAdoWorkItemClient;
import com.archfactory.integration.gitlab.GitLabClient;
import com.archfactory.integration.gitlab.RestGitLabClient;
import com.archfactory.integration.gitlab.SimulatedGitLabClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IntegrationConfiguration {

    @Bean
    @ConditionalOnProperty(name = "archfactory.ado.mode", havingValue = "mock", matchIfMissing = true)
    AdoWorkItemClient mockAdoClient() {
        return new MockAdoWorkItemClient();
    }

    @Bean
    @ConditionalOnProperty(name = "archfactory.ado.mode", havingValue = "rest")
    AdoWorkItemClient restAdoClient(ArchFactoryProperties properties) {
        return new RestAdoWorkItemClient(properties);
    }

    @Bean
    @ConditionalOnProperty(name = "archfactory.gitlab.mode", havingValue = "simulated", matchIfMissing = true)
    GitLabClient simulatedGitLabClient() {
        return new SimulatedGitLabClient();
    }

    @Bean
    @ConditionalOnProperty(name = "archfactory.gitlab.mode", havingValue = "rest")
    GitLabClient restGitLabClient(ArchFactoryProperties properties) {
        return new RestGitLabClient(properties);
    }
}
