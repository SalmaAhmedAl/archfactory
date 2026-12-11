package com.archfactory.web;

import org.springframework.http.HttpStatus;

public class ArchFactoryException extends RuntimeException {

    private final HttpStatus status;

    public ArchFactoryException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static ArchFactoryException badRequest(String message) {
        return new ArchFactoryException(HttpStatus.BAD_REQUEST, message);
    }

    public static ArchFactoryException notFound(String message) {
        return new ArchFactoryException(HttpStatus.NOT_FOUND, message);
    }

    public static ArchFactoryException unauthorized(String message) {
        return new ArchFactoryException(HttpStatus.UNAUTHORIZED, message);
    }

    public static ArchFactoryException forbidden(String message) {
        return new ArchFactoryException(HttpStatus.FORBIDDEN, message);
    }

    public static ArchFactoryException conflict(String message) {
        return new ArchFactoryException(HttpStatus.CONFLICT, message);
    }

    public static ArchFactoryException badGateway(String message) {
        return new ArchFactoryException(HttpStatus.BAD_GATEWAY, message);
    }

    public static ArchFactoryException unavailable(String message) {
        return new ArchFactoryException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
