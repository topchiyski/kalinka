package academy.shelf;

import academy.shelf.archfixture.AdapterThatPicksABug;
import academy.shelf.archfixture.ReachesOutOfTheShelf;
import academy.shelf.archfixture.TouchesTheFileSystem;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each rule of ShelfBoundariesTest fails on a class that breaks it. */
class ArchRuleFixtureTest {

    static void assertFails(ArchRule rule, Class<?> fixture, String... expected) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixture);

        assertThatThrownBy(() -> rule.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(fixture.getSimpleName())
                .hasMessageContainingAll(expected);
    }

    @Test
    void theFileSystemRuleFailsOnAClassThatReadsAFile() {
        assertFails(ShelfBoundariesTest.theShelfDoesNotTouchTheFileSystem, TouchesTheFileSystem.class,
                "Files.readString");
    }

    @Test
    void theStandAloneRuleFailsOnAClassThatNeedsTheServerOrAFramework() {
        assertFails(ShelfBoundariesTest.theShelfNeedsNoOtherModuleAndNoFramework, ReachesOutOfTheShelf.class,
                "academy.server.standin.ServerStandIn", "org.springframework.standin.FrameworkStandIn");
    }

    @Test
    void theWriteRuleFailsOnAClassThatWritesAFile() {
        assertFails(ShelfBoundariesTest.shelfWritesNoFiles, TouchesTheFileSystem.class, "Files.writeString");
    }

    @Test
    void theAdapterRuleFailsOnAnAdapterThatPicksAPlantedBug() {
        assertFails(ShelfBoundariesTest.adaptersOnlyTranslate, AdapterThatPicksABug.class,
                "academy.shelf.bug.PlantedBug");
    }
}
