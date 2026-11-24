
package com.agentgate.agentgate.registry.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ToolRegistryController.class)
public class ToolRegistryExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException exception) {

        String message = exception.getMessage();

        HttpStatus status = "Tool name already registered"
                .equals(message)
                        ? HttpStatus.CONFLICT
                        : HttpStatus.NOT_FOUND;

        return ProblemDetail.forStatusAndDetail(
                status,
                message);
    }
}
