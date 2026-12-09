package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.gateway.guards.JsonSchemaValidator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonSchemaValidatorTest {

    private static final Map<String, Object> REFUND = Json.readMap("""
            {"type":"object","required":["orderId","amountBdt"],
             "properties":{
               "orderId":{"type":"string","pattern":"^ORD-[0-9]+$"},
               "amountBdt":{"type":"number","minimum":1,"maximum":100000},
               "reason":{"type":"string","maxLength":10},
               "tags":{"type":"array","items":{"type":"string"},"maxItems":2}}}
            """);

    private static List<String> check(String json) {
        return JsonSchemaValidator.validate(REFUND, Json.readMap(json), true);
    }

    @Test
    void acceptsValidArguments() {
        assertTrue(check("{\"orderId\":\"ORD-1\",\"amountBdt\":150,\"tags\":[\"a\"]}").isEmpty());
    }

    @Test
    void rejectsWrongTypesMissingFieldsAndBounds() {
        assertFalse(check("{\"orderId\":\"ORD-1\",\"amountBdt\":\"150\"}").isEmpty());
        assertFalse(check("{\"orderId\":\"ORD-1\"}").isEmpty());
        assertFalse(check("{\"orderId\":\"ORD-1\",\"amountBdt\":-5}").isEmpty());
        assertFalse(check("{\"orderId\":\"../x\",\"amountBdt\":5}").isEmpty());
        assertFalse(check("{\"orderId\":\"ORD-1\",\"amountBdt\":5,\"reason\":\"far too long text\"}").isEmpty());
        assertFalse(check("{\"orderId\":\"ORD-1\",\"amountBdt\":5,\"tags\":[\"a\",\"b\",\"c\"]}").isEmpty());
        assertFalse(check("{\"orderId\":\"ORD-1\",\"amountBdt\":{\"v\":5}}").isEmpty());
    }

    @Test
    void strictModeRejectsSmuggledArguments() {
        List<String> errors = check("{\"orderId\":\"ORD-1\",\"amountBdt\":5,\"amount_bdt\":90000}");
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("unknown argument"));
        assertTrue(JsonSchemaValidator.validate(REFUND,
                Json.readMap("{\"orderId\":\"ORD-1\",\"amountBdt\":5,\"extra\":1}"), false).isEmpty());
    }

    @Test
    void integerTypeAcceptsWholeNumbersOnly() {
        Map<String, Object> schema = Map.of("type", "object",
                "properties", Map.of("days", Map.of("type", "integer")));
        assertTrue(JsonSchemaValidator.validate(schema, Map.of("days", 3), true).isEmpty());
        assertFalse(JsonSchemaValidator.validate(schema, Map.of("days", 3.5), true).isEmpty());
    }
}
