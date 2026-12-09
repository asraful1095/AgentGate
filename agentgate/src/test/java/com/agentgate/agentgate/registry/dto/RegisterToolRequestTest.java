
package com.agentgate.agentgate.registry.dto;

import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegisterToolRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setup() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void cleanup() {
        factory.close();
    }

    private RegisterToolRequest request(String name) {
        return new RegisterToolRequest(
                name,
                "Refund customer payments",
                "http://localhost:8081/refund",
                "{\"type\":\"object\"}",
                RiskLevel.HIGH,
                "Finance",
                ToolType.REST);
    }

    @Test
    void validRequestShouldPass() {
        var violations = validator.validate(
                request("issue_refund"));

        assertTrue(violations.isEmpty());
    }

    @Test
    void blankToolNameShouldFail() {
        var violations = validator.validate(
                request(""));

        assertFalse(violations.isEmpty());
    }

    @Test
    void invalidToolNameShouldFail() {
        var violations = validator.validate(
                request("Issue Refund!"));

        assertFalse(violations.isEmpty());
    }

    @Test
    void nullRiskLevelShouldFail() {
        var invalidRequest = new RegisterToolRequest(
                "issue_refund",
                "Refund customer payments",
                "http://localhost:8081/refund",
                "{\"type\":\"object\"}",
                null,
                "Finance",
                ToolType.REST);

        var violations = validator.validate(invalidRequest);

        assertFalse(violations.isEmpty());
    }
}
