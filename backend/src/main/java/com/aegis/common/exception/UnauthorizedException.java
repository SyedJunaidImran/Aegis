package com.aegis.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when authentication or authorization fails.
 */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super(message, HttpStatus.UNAUTHORIZED);
    }
}

