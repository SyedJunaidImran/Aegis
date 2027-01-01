package com.aegis.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a client request violates business logic or validation constraints.
 */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(message, HttpStatus.BAD_REQUEST);
    }
}

