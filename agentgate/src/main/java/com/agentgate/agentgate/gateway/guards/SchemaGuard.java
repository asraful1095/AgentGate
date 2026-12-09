package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** FR5: arguments must match the tool's input schema before forwarding. */
@Component
@Order(40)
public class SchemaGuard implements CallGuard {

    private final boolean strict;
    private final Map<String, Map<String, Object>> parsed = new ConcurrentHashMap<>();

    public SchemaGuard(AgentGateProperties properties) {
        this.strict = properties.guards().rejectUnknownArguments();
    }

    @Override
    public GuardResult check(GuardContext context) {
        String schemaText = context.tool().inputSchema();
        Map<String, Object> schema = parsed.computeIfAbsent(schemaText, Json::readMap);
        if (parsed.size() > 10_000) {
            parsed.clear();
        }
        List<String> errors = JsonSchemaValidator.validate(schema, context.arguments(), strict);
        if (errors.isEmpty()) {
            return GuardResult.proceed();
        }
        return GuardResult.block(Outcome.INVALID_ARGUMENTS,
                "Arguments do not match the tool schema: " + String.join("; ", errors),
                "SCHEMA");
    }
}
