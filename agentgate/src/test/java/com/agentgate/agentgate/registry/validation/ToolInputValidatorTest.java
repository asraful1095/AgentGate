
package com.agentgate.agentgate.registry.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToolInputValidatorTest {

    @Test
    void acceptsHttpsEndpoint() {
        assertDoesNotThrow(() -> ToolInputValidator.validateEndpointUrl(
                "https://example.com/refund"));
    }

    @Test
    void rejectsHttpEndpoint() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "http://example.com/refund"));
    }

    @Test
    void rejectsLocalhost() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://localhost/refund"));
    }

    @Test
    void rejectsPrivateIp() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://192.168.1.10/refund"));
    }

    @Test
    void rejectsIpv6Literal() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://[::1]/refund"));
    }

    @Test
    void rejectsCredentialsInUrl() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://user:pass@example.com/refund"));
    }

    @Test
    void rejectsUrlFragment() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://example.com/refund#secret"));
    }

    @Test
    void rejectsCustomPort() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://example.com:8081/refund"));
    }

    @Test
    void rejectsInvalidHostnameLabel() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateEndpointUrl(
                "https://-invalid.example.com/refund"));
    }

    @Test
    void acceptsBasicJsonSchema() {
        assertDoesNotThrow(() -> ToolInputValidator.validateInputSchema(
                "{\"type\":\"object\"}"));
    }

    @Test
    void acceptsSchemaWithRequiredFields() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "amount": {"type": "number"}
                  },
                  "required": ["amount"]
                }
                """;

        assertDoesNotThrow(() -> ToolInputValidator.validateInputSchema(schema));
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(
                "{invalid-json}"));
    }

    @Test
    void rejectsArrayRootSchema() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(
                "[1,2,3]"));
    }

    @Test
    void rejectsNonObjectSchemaType() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(
                "{\"type\":\"string\"}"));
    }

    @Test
    void rejectsInvalidRequiredType() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(
                "{\"type\":\"object\",\"required\":\"amount\"}"));
    }

    @Test
    void rejectsUnknownRequiredField() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "amount": {"type": "number"}
                  },
                  "required": ["currency"]
                }
                """;

        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(schema));
    }

    @Test
    void rejectsDuplicateRequiredFields() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "amount": {"type": "number"}
                  },
                  "required": ["amount", "amount"]
                }
                """;

        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(schema));
    }

    @Test
    void rejectsNonStringRequiredField() {
        assertThrows(IllegalArgumentException.class, () -> ToolInputValidator.validateInputSchema(
                "{\"type\":\"object\",\"required\":[123]}"));
    }
}
