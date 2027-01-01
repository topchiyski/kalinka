package academy.server.ide;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The IDE table holds only native programs, each with its source, and the systems are told apart by name. */
class IdeTableTest {

    @Test
    void everyWindowsProgramIsAnExeFile() {
        assertThat(IdeTable.ENTRIES).filteredOn(entry -> entry.system() == OperatingSystem.WINDOWS)
                .allSatisfy(entry -> assertThat(entry.programName().toLowerCase(Locale.ROOT)).endsWith(".exe"));
    }

    @Test
    void noEntryIsAScript() {
        assertThat(IdeTable.ENTRIES).allSatisfy(entry -> assertThat(entry.programName().toLowerCase(Locale.ROOT))
                .doesNotEndWith(".bat").doesNotEndWith(".cmd").doesNotEndWith(".sh").doesNotEndWith(".ps1"));
        // The command-line wrappers the vendors name on macOS and Linux: scripts, or links that lead to one.
        assertThat(IdeTable.ENTRIES).flatExtracting(ProgramEntry::places).allSatisfy(place -> {
            String where = place.root() + "/" + place.below();
            assertThat(where).as("an install place").doesNotContain("Toolbox/scripts", "/usr/local/bin",
                    "Contents/Resources/app/bin", "/snap", "flatpak");
            assertThat(where).as("an install place").isNotEqualTo("/usr/bin/code");
            assertThat(place.root()).as("an install place's root").isNotEqualTo("/usr/bin");
        });
    }

    @Test
    void everyRootIsAVariableNameOrAnAbsoluteFolder() {
        assertThat(IdeTable.ENTRIES).flatExtracting(ProgramEntry::places).extracting(InstallPlace::root)
                .allSatisfy(root -> assertThat(root).matches("[A-Za-z_]+|/[A-Za-z]+(/[A-Za-z]+)*"));
    }

    @Test
    void everyEntryNamesWhereItComesFrom() {
        assertThat(IdeTable.ENTRIES).allSatisfy(entry -> assertThat(entry.source()).contains("https://"));
    }

    @Test
    void everyInstallPlaceEndsInItsEntrysProgram() {
        assertThat(IdeTable.ENTRIES).allSatisfy(entry -> assertThat(entry.places())
                .isNotEmpty()
                .allSatisfy(place -> assertThat(place.below()).endsWith("/" + entry.programName())));
    }

    @Test
    void eachIdeHasAWindowsEntry() {
        Set<Ide> onWindows = IdeTable.ENTRIES.stream().filter(entry -> entry.system() == OperatingSystem.WINDOWS)
                .map(ProgramEntry::ide).collect(Collectors.toSet());

        assertThat(onWindows).isEqualTo(EnumSet.allOf(Ide.class));
    }

    @Test
    void everyMacOsAndLinuxRowWaitsForAProvingClick() {
        assertThat(IdeTable.ENTRIES).filteredOn(entry -> entry.system() != OperatingSystem.WINDOWS)
                .allSatisfy(entry -> assertThat(entry.provingClick()).as("the proving click of %s", entry).isEmpty());
        assertThat(IdeTable.ENTRIES).filteredOn(entry -> entry.system() == OperatingSystem.WINDOWS)
                .allSatisfy(entry -> assertThat(entry.provingClick()).as("the proving click of %s", entry).isPresent());
    }

    @Test
    void eachIdeHasAMacOsAndALinuxRow() {
        for (OperatingSystem system : List.of(OperatingSystem.MAC, OperatingSystem.LINUX)) {
            Set<Ide> ides = IdeTable.ENTRIES.stream().filter(entry -> entry.system() == system)
                    .map(ProgramEntry::ide).collect(Collectors.toSet());

            assertThat(ides).as("the IDEs with a row on %s", system).isEqualTo(EnumSet.allOf(Ide.class));
        }
    }

    @Test
    void everyMacOsAndLinuxRowNamesTheInstalledAppLayout() {
        assertThat(IdeTable.ENTRIES).filteredOn(entry -> entry.system() != OperatingSystem.WINDOWS)
                .allSatisfy(entry -> assertThat(entry.source()).as("the source of %s", entry)
                        .contains("not yet clicked", "the installed app layout, not a vendor page", "read 2026-12-17"));
    }

    @Test
    void aSystemNameMapsToItsOperatingSystem() {
        assertThat(OperatingSystem.named("Windows 11")).as("Windows 11").isEqualTo(OperatingSystem.WINDOWS);
        assertThat(OperatingSystem.named("Mac OS X")).as("Mac OS X").isEqualTo(OperatingSystem.MAC);
        assertThat(OperatingSystem.named("Linux")).as("Linux").isEqualTo(OperatingSystem.LINUX);
        assertThat(OperatingSystem.named("")).as("an empty system name").isEqualTo(OperatingSystem.LINUX);
    }

    @Test
    void theCurrentSystemIsTheOneThisJvmNames() {
        assertThat(OperatingSystem.current()).isEqualTo(OperatingSystem.named(System.getProperty("os.name")));
    }

    @Test
    void onlyWindowsIgnoresCaseInAProgramName() {
        assertThat(OperatingSystem.WINDOWS.sameProgramName("Code.exe", "CODE.EXE")).as("Code.exe and CODE.EXE on Windows")
                .isTrue();
        assertThat(OperatingSystem.LINUX.sameProgramName("code", "Code")).as("code and Code on Linux").isFalse();
        assertThat(OperatingSystem.MAC.sameProgramName("code", "code")).as("code and code on macOS").isTrue();
    }

    @Test
    void anIdeIsFoundByItsShortNameOnly() {
        assertThat(Ide.withId("intellij")).as("intellij").hasValue(Ide.INTELLIJ);
        assertThat(Ide.withId("vscode")).as("vscode").hasValue(Ide.VSCODE);
        assertThat(Ide.withId("INTELLIJ")).as("INTELLIJ, in capitals").isEmpty();
        assertThat(Ide.withId("eclipse")).as("eclipse, a name no table knows").isEmpty();
    }
}
