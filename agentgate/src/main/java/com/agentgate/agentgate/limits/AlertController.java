package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alerts")
@Tag(name = "Alerts", description = "FR6 limit-breach alerts")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @GetMapping
    public PageResponse<Alert> list(@RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "50") int size) {
        int p = Paging.page(page);
        int s = Paging.size(size);
        return PageResponse.of(alerts.page(p, s), p, s, alerts.count());
    }

    @PostMapping("/{id}/ack")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledge(@PathVariable long id, Authentication authentication) {
        alerts.acknowledge(id, authentication.getName());
    }
}
