package com.roomscanner.pp.common.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

/** The shared rules pass on correctly layered code and catch each kind of layer violation, in any package. */
class LayeringRulesTest {

    private static final String FIXTURES = "com.roomscanner.pp.common.architecture.fixture.";

    @Test
    void correctlyLayeredCodePasses() {
        JavaClasses good = new ClassFileImporter().importPackages(FIXTURES + "good");

        assertThat(LayeringRules.LAYERS.evaluate(good).hasViolation()).isFalse();
        assertThat(LayeringRules.CONTROLLERS_DONT_USE_REPOSITORIES.evaluate(good).hasViolation()).isFalse();
        assertThat(LayeringRules.CONTROLLERS_IN_WEB.evaluate(good).hasViolation()).isFalse();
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

    @Test
    void aControllerUsingRepositoriesIsReportedEvenInAFeaturePackage() {
        JavaClasses feature = new ClassFileImporter().importPackages(FIXTURES + "feature");

        // LAYERS only sees layer packages, so it misses this; the package-independent rule catches it
        assertThat(LayeringRules.LAYERS.evaluate(feature).hasViolation()).isFalse();
        EvaluationResult result = LayeringRules.CONTROLLERS_DONT_USE_REPOSITORIES.evaluate(feature);

        assertThat(result.hasViolation()).isTrue();
        String report = String.join("\n", result.getFailureReport().getDetails());
        assertThat(report)
                .contains("feature.registration.SignupController")
                .contains("feature.registration.SignupRepository")             // Spring Data repository
                .contains("feature.registration.SignupDao");                   // @Repository class
    }

    @Test
    void aControllerUsingARepositoryInTheLayerPackagesIsReportedToo() {
        JavaClasses bad = new ClassFileImporter().importPackages(FIXTURES + "bad");

        EvaluationResult result = LayeringRules.CONTROLLERS_DONT_USE_REPOSITORIES.evaluate(bad);

        assertThat(String.join("\n", result.getFailureReport().getDetails()))
                .contains("bad.web.ThingEndpoint", "bad.repository.ThingStore");
    }

    @Test
    void kafkaListenersCannotUseRepositoriesOutsideTheLayerPackages() {
        JavaClasses listeners = new ClassFileImporter().importPackages(FIXTURES + "bad.kafka", FIXTURES + "feature");

        assertThat(LayeringRules.LAYERS.evaluate(listeners).hasViolation()).isFalse();
        EvaluationResult result = LayeringRules.KAFKA_LISTENERS_DONT_USE_REPOSITORIES.evaluate(listeners);

        assertThat(result.getFailureReport().getDetails())
                .anySatisfy(detail -> assertThat(detail).contains("MethodListener.repository", "SignupRepository"))
                .anySatisfy(detail -> assertThat(detail).contains("ClassListener.dao", "SignupDao"));
    }

    @Test
    void classAndMethodKafkaListenersMustLiveInKafka() {
        JavaClasses misplaced = new ClassFileImporter().importPackages(FIXTURES + "feature");
        JavaClasses correctlyPlaced = new ClassFileImporter().importPackages(FIXTURES + "bad.kafka");

        assertThat(LayeringRules.KAFKA_LISTENERS_IN_KAFKA.evaluate(misplaced).getFailureReport().getDetails())
                .anySatisfy(detail -> assertThat(detail).contains("feature.registration.SignupListener.on"));
        assertThat(LayeringRules.KAFKA_LISTENER_CLASSES_IN_KAFKA.evaluate(misplaced).getFailureReport().getDetails())
                .anySatisfy(detail -> assertThat(detail).contains("feature.registration.SignupEvents"));
        assertThat(LayeringRules.KAFKA_LISTENERS_IN_KAFKA.evaluate(correctlyPlaced).hasViolation()).isFalse();
        assertThat(LayeringRules.KAFKA_LISTENER_CLASSES_IN_KAFKA.evaluate(correctlyPlaced).hasViolation()).isFalse();
    }

    @Test
    void aNamedControllerCanBeExemptedFromThePackageRuleButNoOther() {
        JavaClasses feature = new ClassFileImporter().importPackages(FIXTURES + "feature");
        String signup = "com.roomscanner.pp.common.architecture.fixture.feature.registration.SignupController";

        EvaluationResult unexempted = LayeringRules.CONTROLLERS_IN_WEB.evaluate(feature);
        assertThat(unexempted.hasViolation()).isTrue();
        assertThat(String.join("\n", unexempted.getFailureReport().getDetails())).contains(signup);

        assertThat(LayeringRules.controllersInWebExcept(signup).evaluate(feature).hasViolation()).isFalse();
        assertThat(LayeringRules.controllersInWebExcept("com.example.OtherController").evaluate(feature)
                .hasViolation()).isTrue();
    }
}
