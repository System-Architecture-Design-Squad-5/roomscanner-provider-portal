package com.roomscanner.pp.common.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.metaAnnotatedWith;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
 * A layer a service doesn't have yet is skipped. {@link #LAYERS} only checks dependencies between layer packages.
 * The direct repository rules for controllers and Kafka listeners also check dependencies outside those packages.
 *
 * <p>A service that runs the rules one by one instead of {@code ArchTests.in(LayeringRules.class)} must add each
 * new rule here to its own {@code ArchitectureTest} too.
 */
public final class LayeringRules {

    private static final String WEB = "..web..";
    private static final String KAFKA = "..kafka..";
    private static final String APPLICATION = "..application..";
    private static final String INTEGRATION = "..integration..";
    private static final String REPOSITORY = "..repository..";
    private static final String DOMAIN = "..domain..";

    /** {@code @RestController} and {@code @Controller} classes (a REST controller is also a controller). */
    private static final DescribedPredicate<JavaClass> CONTROLLERS =
            metaAnnotatedWith("org.springframework.stereotype.Controller").forSubtype();

    /** Spring Data repositories and {@code @Repository} classes. */
    private static final DescribedPredicate<JavaClass> REPOSITORIES =
            assignableTo("org.springframework.data.repository.Repository")
                    .or(metaAnnotatedWith("org.springframework.stereotype.Repository").forSubtype())
                    .as("are repositories");

    private static final DescribedPredicate<CanBeAnnotated> KAFKA_LISTENER =
            metaAnnotatedWith("org.springframework.kafka.annotation.KafkaListener")
                    .or(metaAnnotatedWith("org.springframework.kafka.annotation.KafkaListeners"));

    private static final DescribedPredicate<JavaClass> KAFKA_LISTENER_CLASSES = DescribedPredicate.describe(
            "are Kafka listener classes", type -> KAFKA_LISTENER.test(type)
                    || type.getMethods().stream().anyMatch(KAFKA_LISTENER));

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
    public static final ArchRule CONTROLLERS_IN_WEB = controllersInWebExcept();

    @ArchTest
    public static final ArchRule CONTROLLERS_DONT_USE_REPOSITORIES = noClasses()
            .that(CONTROLLERS.as("are controllers"))
            .should().dependOnClassesThat(REPOSITORIES)
            .allowEmptyShould(true)
            .because("controllers go through an application service, in every package (BE-M02)");

    @ArchTest
    public static final ArchRule KAFKA_LISTENERS_DONT_USE_REPOSITORIES = noClasses()
            .that(KAFKA_LISTENER_CLASSES)
            .should().dependOnClassesThat(REPOSITORIES)
            .allowEmptyShould(true)
            .because("Kafka listeners go through an application service, in every package (BE-M02)");

    @ArchTest
    public static final ArchRule KAFKA_LISTENERS_IN_KAFKA = methods()
            .that(KAFKA_LISTENER.forSubtype())
            .should().beDeclaredInClassesThat().resideInAPackage(KAFKA)
            .allowEmptyShould(true)
            .because("Kafka listeners are the interface layer");

    /** {@code @KafkaListener} on a class (with {@code @KafkaHandler} methods), which the method rule can't see. */
    @ArchTest
    public static final ArchRule KAFKA_LISTENER_CLASSES_IN_KAFKA = classes()
            .that(KAFKA_LISTENER.forSubtype())
            .should().resideInAPackage(KAFKA)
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

    /**
     * {@link #CONTROLLERS_IN_WEB} with named exceptions, for a controller that hasn't moved to {@code web} yet. Name
     * each class fully, and remove it once it has moved, so every new controller is still checked.
     */
    public static ArchRule controllersInWebExcept(String... fullyQualifiedClassNames) {
        DescribedPredicate<JavaClass> checked = CONTROLLERS.as("are controllers");
        if (fullyQualifiedClassNames.length > 0) {
            String names = Arrays.stream(fullyQualifiedClassNames).map(Pattern::quote)
                    .collect(Collectors.joining("|"));
            checked = CONTROLLERS.and(not(nameMatching(names)))
                    .as("are controllers other than " + String.join(", ", fullyQualifiedClassNames));
        }
        return classes()
                .that(checked)
                .should().resideInAPackage(WEB)
                .allowEmptyShould(true)
                .because("REST endpoints are the interface layer");
    }
}
