package academy.core;

import academy.core.archfixture.OnlyReads;
import academy.core.archfixture.WritesWithAStream;
import academy.core.archfixture.WritesWithFiles;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Proves the "only the log package writes files" rule is not vacuous: it fails on violating fixtures. */
class WriteRuleFixtureTest {

    @Test
    void theWriteRuleFailsOnAClassThatWritesThroughFiles() {
        JavaClasses classes = new ClassFileImporter().importClasses(WritesWithFiles.class);

        assertThatThrownBy(() -> CoreBoundariesTest.onlyTheLogPackageWritesFiles.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("WritesWithFiles")
                .hasMessageContaining("writeString");
    }

    @Test
    void theWriteRuleFailsOnAClassThatOpensAFileOutputStream() {
        JavaClasses classes = new ClassFileImporter().importClasses(WritesWithAStream.class);

        assertThatThrownBy(() -> CoreBoundariesTest.onlyTheLogPackageWritesFiles.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("WritesWithAStream")
                .hasMessageContaining("FileOutputStream");
    }

    @Test
    void theWriteRuleAllowsReading() {
        JavaClasses classes = new ClassFileImporter().importClasses(OnlyReads.class);

        assertThatCode(() -> CoreBoundariesTest.onlyTheLogPackageWritesFiles.check(classes)).doesNotThrowAnyException();
    }
}
