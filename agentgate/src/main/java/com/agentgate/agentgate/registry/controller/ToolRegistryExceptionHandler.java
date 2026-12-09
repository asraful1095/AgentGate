
package com.agentgate.agentgate.registry.controller;

import com.agentgate.agentgate.registry.exception.DuplicateToolException;
import com.agentgate.agentgate.registry.exception.ToolNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = ToolRegistryController.class)
public class ToolRegistryExceptionHandler {

    @ExceptionHandler(DuplicateToolException.class)
    public ProblemDetail handleDuplicateTool(
            DuplicateToolException exception) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                exception.getMessage());

        problem.setTitle("Duplicate Tool");
        return problem;
    }

    @ExceptionHandler(ToolNotFoundException.class)
    public ProblemDetail handleToolNotFound(
            ToolNotFoundException exception) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                exception.getMessage());

        problem.setTitle("Tool Not Found");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidTool(
            IllegalArgumentException exception) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                exception.getMessage());

        problem.setTitle("Invalid Tool Definition");
        return problem;
    }
}
