package com.archfactory.ai;

/**
 * One configured model endpoint. {@code apiKey} is never written to logs or audit text.
 */
public final class ConfiguredProvider {

    private final String id;
    private final String kind;
    private final String model;
    private final String baseUrl;
    private final String apiKey;
    private final boolean local;
    private final boolean approved;

    public ConfiguredProvider(
            String id,
            String kind,
            String model,
            String baseUrl,
            String apiKey,
            boolean local,
            boolean approved
    ) {
        this.id = id;
        this.kind = kind;
        this.model = model;
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.local = local;
        this.approved = approved;
    }

    public String id() {
        return id;
    }

    public String kind() {
        return kind;
    }

    public String model() {
        return model;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String apiKey() {
        return apiKey;
    }

    public boolean local() {
        return local;
    }

    public boolean approved() {
        return approved;
    }

    public boolean ollama() {
        return "ollama".equalsIgnoreCase(kind);
    }

    public boolean selectable(boolean allowExternal) {
        if (!approved) {
            return false;
        }
        return local || allowExternal;
    }

    @Override
    public String toString() {
        return "ConfiguredProvider{id=" + id + ", kind=" + kind + ", model=" + model + ", local=" + local + ", approved=" + approved + "}";
    }
}
