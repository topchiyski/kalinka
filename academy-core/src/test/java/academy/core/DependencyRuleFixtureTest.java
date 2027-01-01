package academy.core;

import academy.core.archfixture.DependsOnALibrary;
import academy.core.archfixture.OnlyReads;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TEST-CONDITION-ARCHITECTURE-08 can fail: it rejects a class that depends on a library outside the JDK and Jackson.
 */
class DependencyRuleFixtureTest {

    @Test
    void theDependencyRuleFailsOnAClassThatUsesAnotherLibrary() {
        JavaClasses classes = new ClassFileImporter().importClasses(DependsOnALibrary.class);

        assertThatThrownBy(() -> CoreBoundariesTest.coreDependsOnlyOnTheJdkAndJackson.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("DependsOnALibrary")
                .hasMessageContaining("org.junit.jupiter.api.Assertions");
    }

    @Test
    void theDependencyRuleAllowsTheJdk() {
        JavaClasses classes = new ClassFileImporter().importClasses(OnlyReads.class);

        assertThatCode(() -> CoreBoundariesTest.coreDependsOnlyOnTheJdkAndJackson.check(classes))
                .doesNotThrowAnyException();
    }
}
