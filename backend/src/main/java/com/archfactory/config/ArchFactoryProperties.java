package com.archfactory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "archfactory")
public class ArchFactoryProperties {

    private String demoUser = "demo.architect";
    private String actorHeader = "X-Archfactory-Actor";
    private final Ai ai = new Ai();
    private final Ado ado = new Ado();
    private final Gitlab gitlab = new Gitlab();
    private final Webhooks webhooks = new Webhooks();
    private final Mcp mcp = new Mcp();

    public String getDemoUser() {
        return demoUser;
    }

    public void setDemoUser(String demoUser) {
        this.demoUser = demoUser;
    }

    public String getActorHeader() {
        return actorHeader;
    }

    public void setActorHeader(String actorHeader) {
        this.actorHeader = actorHeader;
    }

    public Ai getAi() {
        return ai;
    }

    public Ado getAdo() {
        return ado;
    }

    public Gitlab getGitlab() {
        return gitlab;
    }

    public Webhooks getWebhooks() {
        return webhooks;
    }

    public Mcp getMcp() {
        return mcp;
    }

    public static class Ai {
        private String model = "llama3.1:8b";
        private boolean allowExternalProviders = false;
        private String routingMode = "default";
        private String ollamaBaseUrl = "http://localhost:11434";
        private List<Provider> providers = new ArrayList<>();

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public boolean isAllowExternalProviders() {
            return allowExternalProviders;
        }

        public void setAllowExternalProviders(boolean allowExternalProviders) {
            this.allowExternalProviders = allowExternalProviders;
        }

        public String getRoutingMode() {
            return routingMode;
        }

        public void setRoutingMode(String routingMode) {
            this.routingMode = routingMode;
        }

        public String getOllamaBaseUrl() {
            return ollamaBaseUrl;
        }

        public void setOllamaBaseUrl(String ollamaBaseUrl) {
            this.ollamaBaseUrl = ollamaBaseUrl;
        }

        public List<Provider> getProviders() {
            return providers;
        }

        public void setProviders(List<Provider> providers) {
            this.providers = providers == null ? new ArrayList<>() : providers;
        }
    }

    public static class Provider {
        private String id = "";
        private String kind = "ollama";
        private String model = "";
        private String baseUrl = "";
        private String apiKey = "";
        private boolean approved = false;
        private boolean local = true;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getKind() {
            return kind;
        }

        public void setKind(String kind) {
            this.kind = kind;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public boolean isApproved() {
            return approved;
        }

        public void setApproved(boolean approved) {
            this.approved = approved;
        }

        public boolean isLocal() {
            return local;
        }

        public void setLocal(boolean local) {
            this.local = local;
        }
    }

    public static class Webhooks {
        private boolean enabled = false;
        private String secret = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }
    }

    public static class Mcp {
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Ado {
        private String mode = "mock";
        private String organization = "";
        private String project = "";
        private String pat = "";

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getOrganization() {
            return organization;
        }

        public void setOrganization(String organization) {
            this.organization = organization;
        }

        public String getProject() {
            return project;
        }

        public void setProject(String project) {
            this.project = project;
        }

        public String getPat() {
            return pat;
        }

        public void setPat(String pat) {
            this.pat = pat;
        }
    }

    public static class Gitlab {
        private String mode = "simulated";
        private String baseUrl = "";
        private String token = "";
        private String projectId = "";

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }

        public String getProjectId() {
            return projectId;
        }

        public void setProjectId(String projectId) {
            this.projectId = projectId;
        }
    }
}
