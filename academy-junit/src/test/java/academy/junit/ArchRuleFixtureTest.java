package academy.junit;

import academy.junit.archfixture.AsksARequestForItsMethod;
import academy.junit.archfixture.LoadsAClassByName;
import academy.junit.archfixture.NamesAVerdict;
import academy.junit.archfixture.NamingHelper;
import academy.junit.archfixture.ReachesTheServerAndTheShelf;
import academy.junit.archfixture.ReadsAProperty;
import academy.junit.archfixture.ReadsTheEnvironment;
import academy.junit.archfixture.SelectsABug;
import academy.testkit.TestCase;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each rule of JunitBoundariesTest that guards the grading engine fails on a class that breaks it. */
class ArchRuleFixtureTest {

    static void assertFails(ArchRule rule, Class<?> fixture, String expected) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixture);

        assertThatThrownBy(() -> rule.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(fixture.getSimpleName())
                .hasMessageContaining(expected);
    }

    @Test
    void theTestJvmRuleFailsOnAClassThatNeedsTheServerOrTheShelf() {
        assertFails(JunitBoundariesTest.junitDependsOnNeitherTheServerNorTheShelf, ReachesTheServerAndTheShelf.class,
                "academy.server.standin.ServerStandIn");
        assertFails(JunitBoundariesTest.junitDependsOnNeitherTheServerNorTheShelf, ReachesTheServerAndTheShelf.class,
                "academy.shelf.standin.ShelfStandIn");
    }

    @Test
    void theSeamRuleFailsOnAClassThatSelectsABug() {
        assertFails(JunitBoundariesTest.onlyATargetSelectsABug, SelectsABug.class, "CurrentBug.set");
    }

    @Test
    void theVerdictRuleFailsOnAClassThatNamesAVerdict() {
        assertFails(JunitBoundariesTest.oneClassDecidesAVerdict, NamesAVerdict.class, "Verdict.CAUGHT");
    }

    @Test
    void theSettingsRuleFailsOnAMethodReferenceToTheEnvironment() {
        assertFails(JunitBoundariesTest.settingsEnterThroughOneDoor, ReadsTheEnvironment.class, "getenv");
    }

    @Test
    void theSettingsRuleFailsOnACallThatReadsAProperty() {
        assertFails(JunitBoundariesTest.settingsEnterThroughOneDoor, ReadsAProperty.class, "getProperty");
    }

    @Test
    void thePublicTypesRuleFailsOnAPublicTypeThatIsNotListed() {
        assertFails(JunitBoundariesTest.thePublicTypesAreAList, NamingHelper.class, "NamingHelper");
    }

    @Test
    void theNamingRuleFailsOnAHelper() {
        assertFails(JunitBoundariesTest.aNameSaysWhatAClassIs, NamingHelper.class, "Helper");
    }

    @Test
    @TestCase("TEST-CONDITION-ARCHITECTURE-17")
    void theReflectionRuleFailsOnAClassLoadedByName() {
        assertFails(JunitBoundariesTest.reflectionIsListed, LoadsAClassByName.class, "java.lang.Class.forName");
    }

    @Test
    @TestCase("TEST-CONDITION-ARCHITECTURE-17")
    void theReflectionRulePassesAGetMethodCallOnAnotherType() {
        JavaClasses classes = new ClassFileImporter().importClasses(AsksARequestForItsMethod.class);

        assertThatCode(() -> JunitBoundariesTest.reflectionIsListed.check(classes))
                .as("the reflection rule on a call named getMethod whose receiver is not Class")
                .doesNotThrowAnyException();
    }
}
