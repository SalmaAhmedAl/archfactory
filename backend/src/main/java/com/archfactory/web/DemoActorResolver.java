package com.archfactory.web;

import com.archfactory.config.ArchFactoryProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class DemoActorResolver {

    private final ArchFactoryProperties properties;

    public DemoActorResolver(ArchFactoryProperties properties) {
        this.properties = properties;
    }

    // TODO(real-integration): replace this demo header with OIDC/SSO (for example Entra ID).
    // Map the authenticated principal to the actor. X-Archfactory-Actor is only a local demo label.
    // It is not authentication and must not be treated as an authorization boundary.
    public String resolve(HttpServletRequest request) {
        String headerName = properties.getActorHeader();
        String header = headerName == null ? null : request.getHeader(headerName);
        if (header != null && !header.isBlank()) {
            String trimmed = header.trim();
            if (trimmed.length() > 200) {
                throw ArchFactoryException.badRequest("Actor header is too long");
            }
            return trimmed;
        }
        String demoUser = properties.getDemoUser();
        return demoUser == null || demoUser.isBlank() ? "demo.architect" : demoUser.trim();
    }
}
