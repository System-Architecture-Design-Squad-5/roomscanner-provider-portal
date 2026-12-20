package com.roomscanner.pp.common.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The layering every Provider service follows (report §4, BE-S01, BE-M02, BE-M05): interface → application →
 * integration / data access, with the domain used only below the interface. Each service runs these rules in its
 * own {@code ArchitectureTest}, so CI fails when code breaks them.
 *
 * <p>Packages, under {@code com.roomscanner.pp.<service>}:
 * <ul>
 *   <li>{@code web}, {@code kafka}: interface layer (REST controllers, Kafka listeners)</li>
 *   <li>{@code application}: services and their DTOs</li>
 *   <li>{@code integration}: outgoing adapters (event publishers, image storage, cache)</li>
 *   <li>{@code repository}: data access (Spring Data repositories)</li>
 *   <li>{@code domain}: entities and value types</li>
 * </ul>
 * A layer a service doesn't have yet is skipped.
 */
public final class LayeringRules {

    private static final String WEB = "..web..";
    private static final String KAFKA = "..kafka..";
    private static final String APPLICATION = "..application..";
    private static final String INTEGRATION = "..integration..";
    private static final String REPOSITORY = "..repository..";
    private static final String DOMAIN = "..domain..";

    private LayeringRules() {
    }

    @ArchTest
    public static final ArchRule LAYERS = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("Interface").definedBy(WEB, KAFKA)
            .layer("Application").definedBy(APPLICATION)
            .layer("Integration").definedBy(INTEGRATION)
            .layer("Data access").definedBy(REPOSITORY)
            .layer("Domain").definedBy(DOMAIN)
            .whereLayer("Interface").mayNotBeAccessedByAnyLayer()
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Interface")
            .whereLayer("Integration").mayOnlyBeAccessedByLayers("Application")
            .whereLayer("Data access").mayOnlyBeAccessedByLayers("Application")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Integration", "Data access")
            .because("controllers and listeners go through the application layer, which alone uses data access "
                    + "and adapters; entities stay behind DTOs (BE-M02, BE-M05)");

    @ArchTest
    public static final ArchRule CONTROLLERS_IN_WEB = classes()
            .that().areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
            .or().areAnnotatedWith("org.springframework.stereotype.Controller")
            .should().resideInAPackage(WEB)
            .allowEmptyShould(true)
            .because("REST endpoints are the interface layer");

    @ArchTest
    public static final ArchRule KAFKA_LISTENERS_IN_KAFKA = methods()
            .that().areAnnotatedWith("org.springframework.kafka.annotation.KafkaListener")
            .should().beDeclaredInClassesThat().resideInAPackage(KAFKA)
            .allowEmptyShould(true)
            .because("Kafka listeners are the interface layer");

    @ArchTest
    public static final ArchRule REPOSITORIES_IN_REPOSITORY = classes()
            .that().areAssignableTo("org.springframework.data.repository.Repository")
            .should().resideInAPackage(REPOSITORY)
            .allowEmptyShould(true)
            .because("database access is the data-access layer");

    @ArchTest
    public static final ArchRule ENTITIES_IN_DOMAIN = classes()
            .that().areAnnotatedWith("jakarta.persistence.Entity")
            .should().resideInAPackage(DOMAIN)
            .allowEmptyShould(true)
            .because("entities are domain types, never returned by the interface layer");
}
