package com.agentgate.agentgate.support;

import com.agentgate.agentgate.common.AgentGateProperties;

import java.time.Duration;
import java.util.Set;

/** Default configuration for plain unit tests (no Spring context). */
public final class TestProperties {

    private TestProperties() {
    }

    public static AgentGateProperties defaults() {
        return withWriteCap(20);
    }

    public static AgentGateProperties withWriteCap(int writesPerHour) {
        return new AgentGateProperties(
                new AgentGateProperties.Policy(Duration.ofSeconds(5), Duration.ofMinutes(5)),
                new AgentGateProperties.Approval(Duration.ofMinutes(15), Duration.ofSeconds(5),
                        null, "http://localhost/approvals.html"),
                new AgentGateProperties.Limits(12000, 30000, 200000, 1000000, 100000, writesPerHour),
                new AgentGateProperties.Guards(16384, true),
                new AgentGateProperties.Registry(Set.of(), Duration.ofSeconds(5)),
                new AgentGateProperties.Health(50f, 10, 5, Duration.ofSeconds(30)),
                new AgentGateProperties.Audit(false),
                new AgentGateProperties.Alerts(null));
    }
}
