package com.archfactory.factory;

import com.archfactory.audit.AuditCommand;
import com.archfactory.audit.AuditSink;
import com.archfactory.config.ArchFactoryProperties;
import com.archfactory.web.ArchFactoryException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Temporary shared-secret gate for inbound work-item webhooks.
 * TODO(real-integration): replace this header check with provider HMAC signature verification
 * of the raw request body. Do not treat a blank secret as allow.
 */
public class WebhookGate {

    public static final String SECRET_HEADER = "X-Archfactory-Webhook-Secret";

    private final ArchFactoryProperties properties;
    private final AuditSink auditSink;

    public WebhookGate(ArchFactoryProperties properties, AuditSink auditSink) {
        this.properties = properties;
        this.auditSink = auditSink;
    }

    public boolean enabled() {
        return properties.getWebhooks().isEnabled();
    }

    public void authorize(String providedSecret) {
        String expected = properties.getWebhooks().getSecret();
        if (expected == null || expected.isBlank() || !constantTimeEquals(expected, providedSecret)) {
            auditSink.append(AuditCommand.of(
                    "factory",
                    "FACTORY_WEBHOOK_REJECTED",
                    "webhook",
                    null,
                    null,
                    "webhook-secret",
                    "rejected",
                    "FAILED"));
            throw ArchFactoryException.unauthorized("Webhook signature was rejected");
        }
    }

    static boolean constantTimeEquals(String expected, String provided) {
        if (expected == null || provided == null) {
            return false;
        }
        byte[] left = expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = provided.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }
}
