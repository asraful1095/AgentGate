package com.agentgate.agentgate.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * C6: the module and layer boundaries chosen in ADR-0003, enforced as tests.
 * Feature modules are the top-level packages under com.agentgate.agentgate.
 */
@AnalyzeClasses(packages = "com.agentgate.agentgate", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String ROOT = "com.agentgate.agentgate.";

    @ArchTest
    static final ArchRule modulesHaveNoCycles = slices()
            .matching("com.agentgate.agentgate.(*)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule commonDependsOnNoFeature = noClasses()
            .that().resideInAPackage(ROOT + "common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    ROOT + "registry..", ROOT + "policy..", ROOT + "approval..", ROOT + "audit..",
                    ROOT + "gateway..", ROOT + "mcp..", ROOT + "killswitch..", ROOT + "limits..",
                    ROOT + "health..", ROOT + "agents..", ROOT + "security..");

    @ArchTest
    static final ArchRule onlyEntryPointsUseTheGateway = noClasses()
            .that().resideOutsideOfPackages(ROOT + "gateway..", ROOT + "mcp..")
            .should().dependOnClassesThat().resideInAPackage(ROOT + "gateway..");

    @ArchTest
    static final ArchRule approvalDoesNotKnowTheGateway = noClasses()
            .that().resideInAPackage(ROOT + "approval..")
            .should().dependOnClassesThat().resideInAnyPackage(ROOT + "gateway..", ROOT + "killswitch..");

    @ArchTest
    static final ArchRule policyEngineIsIndependent = noClasses()
            .that().resideInAPackage(ROOT + "policy..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    ROOT + "gateway..", ROOT + "approval..", ROOT + "registry..", ROOT + "audit..");

    @ArchTest
    static final ArchRule auditDependsOnlyOnCommon = noClasses()
            .that().resideInAPackage(ROOT + "audit..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    ROOT + "gateway..", ROOT + "approval..", ROOT + "registry..", ROOT + "policy..",
                    ROOT + "killswitch..", ROOT + "limits..", ROOT + "mcp..");

    @ArchTest
    static final ArchRule controllersDoNotTouchRepositories = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository");

    @ArchTest
    static final ArchRule guardsLiveInTheGateway = classes()
            .that().implement(ROOT + "gateway.CallGuard")
            .should().resideInAPackage(ROOT + "gateway.guards..");
}
