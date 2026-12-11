package com.archfactory.ai;

import com.archfactory.web.ArchFactoryException;
import org.springframework.http.HttpStatus;

/**
 * Thrown before any socket is opened when an external provider is not approved.
 * The prompt is not included in the message and is not sent.
 */
public class ProviderBlockedException extends ArchFactoryException {

    public ProviderBlockedException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
