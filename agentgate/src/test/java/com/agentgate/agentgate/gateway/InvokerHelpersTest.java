package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.gateway.invoke.InvokerTestAccess;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InvokerHelpersTest {

    @Test
    void fillsAndEncodesPathTemplates() {
        Map<String, Object> args = new HashMap<>(Map.of("orderId", "ORD 1/2", "expand", true));
        String url = InvokerTestAccess.fillTemplate("http://tools/orders/{orderId}", args);
        assertEquals("http://tools/orders/ORD%201%2F2", url);
        assertEquals(Map.of("expand", true), args);
        assertThrows(IllegalArgumentException.class,
                () -> InvokerTestAccess.fillTemplate("http://tools/orders/{orderId}", new HashMap<>()));
    }

    @Test
    void readsJsonRpcMessageFromEventStream() {
        String stream = "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{\"ok\":true}}\n\n";
        Map<String, Object> message = InvokerTestAccess.fromEventStream(stream, 7L);
        assertEquals(Map.of("ok", true), message.get("result"));
    }
}
