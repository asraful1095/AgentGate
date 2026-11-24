
package com.agentgate.agentgate.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/gateway")
public class GatewayController {

    @GetMapping("/status")
    public Map<String, String> getStatus() {
        return Map.of(
                "application", "AgentGate",
                "status", "RUNNING",
                "message", "AgentGate REST API is working");
    }
}
