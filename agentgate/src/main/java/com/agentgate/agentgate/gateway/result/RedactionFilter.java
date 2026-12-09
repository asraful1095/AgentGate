package com.agentgate.agentgate.gateway.result;

import com.agentgate.agentgate.common.Redactor;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.ResultFilter;
import com.agentgate.agentgate.gateway.invoke.ToolResult;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR5: masks e-mail, Bangladeshi phone and NID numbers per agent clearance. */
@Component
@Order(10)
public class RedactionFilter implements ResultFilter {

    @Override
    public ToolResult apply(ToolResult result, GuardContext context) {
        return result.withBody(Redactor.redact(result.body(), context.call().context().clearance()));
    }
}
