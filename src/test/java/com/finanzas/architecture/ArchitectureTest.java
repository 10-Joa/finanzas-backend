package com.finanzas.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Reglas de arquitectura (hexagonal + monolito modular). Si alguien las rompe, el build falla.
 * Ver docs/03-BACK.md (G3 y G4).
 */
@AnalyzeClasses(packages = "com.finanzas", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String[] MODULES = {
        "identity", "ledger", "recurring", "installments", "projects", "savings",
        "reports", "imports", "budgets", "audit", "backups"
    };

    /** El dominio es Java puro: sin Spring, sin Reactor, sin capas externas. */
    @ArchTest
    static final ArchRule domain_is_pure = noClasses().that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..application..", "..adapter..", "org.springframework..", "reactor..");

    /** La aplicación (casos de uso) no conoce a los adaptadores. */
    @ArchTest
    static final ArchRule application_does_not_know_adapters = noClasses().that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage("..adapter..", "com.finanzas.shared.web..");

    /** Los adaptadores de entrada pasan por los puertos de entrada, no por la implementación ni por los adaptadores de salida. */
    @ArchTest
    static final ArchRule inbound_adapters_use_ports_only = noClasses().that().resideInAPackage("..adapter.in..")
            .should().dependOnClassesThat().resideInAnyPackage("..adapter.out..", "..application.service..");

    /** Los adaptadores de salida no dependen de los de entrada ni de la implementación de los casos de uso. */
    @ArchTest
    static final ArchRule outbound_adapters_do_not_use_inbound = noClasses().that().resideInAPackage("..adapter.out..")
            .should().dependOnClassesThat().resideInAnyPackage("..adapter.in..", "..application.service..");

    /** ledger es el núcleo: no depende de ningún otro módulo de negocio. */
    @ArchTest
    static final ArchRule ledger_is_independent = noClasses().that().resideInAPackage("com.finanzas.ledger..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.finanzas.recurring..", "com.finanzas.installments..", "com.finanzas.projects..",
                    "com.finanzas.savings..", "com.finanzas.reports..", "com.finanzas.imports..",
                    "com.finanzas.budgets..", "com.finanzas.audit..", "com.finanzas.backups..");

    /** reports es de solo lectura: lee con SQL y de los demás módulos de negocio no usa nada, salvo identity.api. */
    @ArchTest
    static final ArchRule reports_only_reads = noClasses().that().resideInAPackage("com.finanzas.reports..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.finanzas.ledger..", "com.finanzas.recurring..", "com.finanzas.installments..",
                    "com.finanzas.projects..", "com.finanzas.savings..", "com.finanzas.imports..",
                    "com.finanzas.budgets..", "com.finanzas.audit..");

    /** Un módulo solo puede usar el paquete api de otro módulo, nunca su dominio, aplicación o adaptadores. */
    @ArchTest
    static void modules_only_use_other_modules_api(JavaClasses classes) {
        for (String module : MODULES) {
            String base = "com.finanzas." + module;
            noClasses().that().resideOutsideOfPackages(base + "..", "com.finanzas.bootstrap..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            base + ".domain..", base + ".application..", base + ".adapter..")
                    .because("el módulo " + module + " solo se usa a través de " + base + ".api")
                    .check(classes);
        }
    }
}
