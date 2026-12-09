package com.agentgate.agentgate.audit;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * The QA3 "verify command":
 * {@code java -jar agentgate.jar --agentgate.audit.verify-and-exit=true}
 * prints the verification result and exits 0 (valid) or 2 (tampered).
 */
@Component
@ConditionalOnProperty(name = "agentgate.audit.verify-and-exit", havingValue = "true")
public class AuditVerifyCommand implements ApplicationRunner {

    private final AuditService audit;
    private final ApplicationContext context;

    public AuditVerifyCommand(AuditService audit, ApplicationContext context) {
        this.audit = audit;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        AuditService.Verification result = audit.verify();
        System.out.println(result.valid()
                ? "AUDIT CHAIN VALID - " + result.rowsChecked() + " rows checked"
                : "AUDIT CHAIN TAMPERED - first invalid row " + result.firstInvalidRowId()
                        + " (" + result.reason() + ")");
        int code = result.valid() ? 0 : 2;
        System.exit(SpringApplication.exit(context, (ExitCodeGenerator) () -> code));
    }
}
