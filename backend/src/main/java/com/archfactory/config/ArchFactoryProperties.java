package com.archfactory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "archfactory")
public class ArchFactoryProperties {

    private String demoUser = "demo.architect";
    private String actorHeader = "X-Archfactory-Actor";
    private final Ai ai = new Ai();
    private final Ado ado = new Ado();
    private final Gitlab gitlab = new Gitlab();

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

    public static class Ai {
        private String model = "llama3.1:8b";

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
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
