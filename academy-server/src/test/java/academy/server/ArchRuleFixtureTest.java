package academy.server;

import academy.archfixture.ControllerThatWritesAFile;
import academy.server.archfixture.AdapterThatPicksABug;
import academy.server.archfixture.AppendsToTheLogDirectly;
import academy.server.archfixture.GoesOnline;
import academy.server.archfixture.StartsAProcess;
import academy.server.archfixture.UsesTheRegistry;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each rule of ServerBoundariesTest fails on a class that breaks it. */
class ArchRuleFixtureTest {

    static void assertFails(ArchRule rule, Class<?> fixture, String expected) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixture);

        assertThatThrownBy(() -> rule.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(fixture.getSimpleName())
                .hasMessageContaining(expected);
    }

    @Test
    void theBugRuleFailsOnAClassOutsideTheShelfThatUsesTheRegistry() {
        assertFails(ServerBoundariesTest.bugsStayInsideTheShelf, UsesTheRegistry.class, "PlantedBug");
    }

    @Test
    void theAdapterRuleFailsOnAnAdapterThatPicksAPlantedBug() {
        assertFails(ServerBoundariesTest.adaptersOnlyTranslate, AdapterThatPicksABug.class, "PlantedBug");
    }

    @Test
    void theControllerRuleFailsOnAControllerThatTouchesAFile() {
        assertFails(ServerBoundariesTest.controllersDoNotTouchTheFileSystem, ControllerThatWritesAFile.class,
                "Files.writeString");
    }

    @Test
    void theWriteRuleFailsOnAClassThatWritesAFile() {
        assertFails(ServerBoundariesTest.serverWritesNoFiles, ControllerThatWritesAFile.class, "Files.writeString");
    }

    @Test
    void theOnlineRuleFailsOnASecondClassThatGoesOnline() {
        assertFails(ServerBoundariesTest.onlyTheClipFetcherGoesOnline, GoesOnline.class, "URLConnection");
    }

    @Test
    void theLogRuleFailsOnAClassOtherThanProgressLogThatAppendsToTheLog() {
        assertFails(ServerBoundariesTest.onlyProgressLogChangesTheLog, AppendsToTheLogDirectly.class, "EventLog");
    }

    @Test
    void theProcessRuleFailsOnASecondClassThatStartsAProcess() {
        assertFails(ServerBoundariesTest.onlyTheLauncherStartsProcesses, StartsAProcess.class, "ProcessBuilder");
    }
}
