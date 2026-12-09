package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.killswitch.KillSwitchService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR8: blocks calls covered by an active kill switch. */
@Component
@Order(20)
public class KillSwitchGuard implements CallGuard {

    private final KillSwitchService killSwitches;

    public KillSwitchGuard(KillSwitchService killSwitches) {
        this.killSwitches = killSwitches;
    }

    @Override
    public GuardResult check(GuardContext context) {
        return killSwitches.blocking(context.agentId(), context.tool().name(),
                        context.tool().writeOperation())
                .map(sw -> GuardResult.block(Outcome.KILLED,
                        "Blocked by kill switch " + sw.describe()
                                + (sw.reason() == null ? "" : ": " + sw.reason()),
                        "KILL_SWITCH:" + sw.id()))
                .orElse(GuardResult.proceed());
    }
}
