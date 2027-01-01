package com.aegis.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when an authenticated user attempts an operation on a resource
 * they do not have permission to access or modify (HTTP 403 Forbidden).
 */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(message, HttpStatus.FORBIDDEN);
    }
}

