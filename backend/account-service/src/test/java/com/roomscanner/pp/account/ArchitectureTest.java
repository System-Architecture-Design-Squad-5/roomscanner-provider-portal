package com.roomscanner.pp.account;

import com.roomscanner.pp.common.architecture.LayeringRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Runs the shared layering rules (common's LayeringRules) on this service's production code (#307).
 *
 * <p>CONTROLLERS_IN_WEB is skipped for now: account-service still groups code by feature (registration/,
 * activation/). #327 moves it into layer packages and turns the rule back on.
 */
@AnalyzeClasses(packages = "com.roomscanner.pp.account", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule LAYERS = LayeringRules.LAYERS;

    @ArchTest
    static final ArchRule KAFKA_LISTENERS_IN_KAFKA = LayeringRules.KAFKA_LISTENERS_IN_KAFKA;

    @ArchTest
    static final ArchRule REPOSITORIES_IN_REPOSITORY = LayeringRules.REPOSITORIES_IN_REPOSITORY;

    @ArchTest
    static final ArchRule ENTITIES_IN_DOMAIN = LayeringRules.ENTITIES_IN_DOMAIN;
}
