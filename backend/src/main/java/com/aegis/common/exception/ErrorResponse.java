package com.aegis.common.exception;

import lombok.*;

import java.time.Instant;
import java.util.Map;

/**
 * Standard structured API error response payload.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ErrorResponse {

    private Instant timestamp;
    private int status;
    private String error;
    private String message;
    private String path;
    private Map<String, String> validationErrors;
}

