package com.roomscanner.pp.account;

import com.roomscanner.pp.common.architecture.LayeringRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Runs the shared layering rules (common's LayeringRules) on this service's production code (#307).
 *
 * <p>One exception: {@code RegistrationController} is still in the {@code registration} feature package, so it is
 * exempt from the controller-package rule by name. Every other controller is checked. #327 moves it to {@code web}
 * and removes the exception.
 */
@AnalyzeClasses(packages = "com.roomscanner.pp.account", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule LAYERS = LayeringRules.LAYERS;

    @ArchTest
    static final ArchRule CONTROLLERS_IN_WEB =
            LayeringRules.controllersInWebExcept("com.roomscanner.pp.account.registration.RegistrationController");

    @ArchTest
    static final ArchRule CONTROLLERS_DONT_USE_REPOSITORIES = LayeringRules.CONTROLLERS_DONT_USE_REPOSITORIES;

    @ArchTest
    static final ArchRule KAFKA_LISTENERS_DONT_USE_REPOSITORIES = LayeringRules.KAFKA_LISTENERS_DONT_USE_REPOSITORIES;

    @ArchTest
    static final ArchRule KAFKA_LISTENERS_IN_KAFKA = LayeringRules.KAFKA_LISTENERS_IN_KAFKA;

    @ArchTest
    static final ArchRule KAFKA_LISTENER_CLASSES_IN_KAFKA = LayeringRules.KAFKA_LISTENER_CLASSES_IN_KAFKA;

    @ArchTest
    static final ArchRule REPOSITORIES_IN_REPOSITORY = LayeringRules.REPOSITORIES_IN_REPOSITORY;

    @ArchTest
    static final ArchRule ENTITIES_IN_DOMAIN = LayeringRules.ENTITIES_IN_DOMAIN;
}
