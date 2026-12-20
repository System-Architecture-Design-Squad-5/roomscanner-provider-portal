package com.roomscanner.pp.common.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

/** The shared rules pass on correctly layered code and catch each kind of layer violation. */
class LayeringRulesTest {

    private static final String FIXTURES = "com.roomscanner.pp.common.architecture.fixture.";

    @Test
    void correctlyLayeredCodePasses() {
        JavaClasses good = new ClassFileImporter().importPackages(FIXTURES + "good");

        assertThat(LayeringRules.LAYERS.evaluate(good).hasViolation()).isFalse();
    }

    @Test
    void wrongWayDependenciesAreReported() {
        JavaClasses bad = new ClassFileImporter().importPackages(FIXTURES + "bad");

        EvaluationResult result = LayeringRules.LAYERS.evaluate(bad);

        assertThat(result.hasViolation()).isTrue();
        String report = String.join("\n", result.getFailureReport().getDetails());
        assertThat(report)
                .contains("bad.web.ThingEndpoint", "bad.repository.ThingStore")   // controller → repository
                .contains("bad.domain.Thing")                                     // controller → entity
                .contains("bad.application.ThingService");                        // application → controller
    }
}
