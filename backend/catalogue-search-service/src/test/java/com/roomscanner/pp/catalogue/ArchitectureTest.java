package com.roomscanner.pp.catalogue;

import com.roomscanner.pp.common.architecture.LayeringRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

/** Runs the shared layering rules (common's LayeringRules) on this service's production code (#307). */
@AnalyzeClasses(packages = "com.roomscanner.pp.catalogue", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchTests LAYERING = ArchTests.in(LayeringRules.class);
}
