package academy.server.ide;

import java.util.List;
import java.util.Optional;

/**
 * The IDE programs Kalinka knows, as data: another IDE or another system is one more row. A program that is a script
 * (idea.bat, idea.sh, the Toolbox scripts) or a command-line wrapper never gets a row, because the server starts no
 * script. The Windows rows were proved by a click on a real computer. The macOS and Linux rows come from the installed
 * app layout, not a vendor page, and are used only while the server tries unclicked programs, until a click proves
 * each one.
 */
final class IdeTable {

    private static final String JETBRAINS_SOURCES = "clicked on Windows 11 with IntelliJ IDEA 2026.3.1;"
            + " https://www.jetbrains.com/help/idea/working-with-the-ide-features-from-command-line.html,"
            + " read 2026-12-13 08:44 UTC";
    private static final String MICROSOFT_SOURCES = "clicked on Windows 11;"
            + " https://code.visualstudio.com/docs/configure/command-line, read 2026-12-13 08:44 UTC";
    private static final String UNCLICKED = "not yet clicked; from the installed app layout, not a vendor page;"
            + " vendor pages read 2026-12-17: ";
    private static final String JETBRAINS_PAGES = UNCLICKED
            + "https://www.jetbrains.com/help/idea/working-with-the-ide-features-from-command-line.html,"
            + " https://www.jetbrains.com/help/idea/installation-guide.html";
    private static final String MICROSOFT_MAC_PAGES = UNCLICKED + "https://code.visualstudio.com/docs/setup/mac,"
            + " https://code.visualstudio.com/docs/configure/command-line";
    private static final String MICROSOFT_LINUX_PAGES = UNCLICKED + "https://code.visualstudio.com/docs/setup/linux,"
            + " https://code.visualstudio.com/docs/configure/command-line";
    private static final String MAC_VISUAL_STUDIO_CODE = "Visual Studio Code.app/Contents/MacOS/";

    static final List<ProgramEntry> ENTRIES = List.of(
            new ProgramEntry(Ide.INTELLIJ, OperatingSystem.WINDOWS, "idea64.exe",
                    List.of(new InstallPlace("ProgramFiles", "JetBrains/IntelliJ IDEA*/bin/idea64.exe")),
                    JETBRAINS_SOURCES, Optional.of("Windows 11, IntelliJ IDEA 2026.3.1, date not recorded")),
            new ProgramEntry(Ide.VSCODE, OperatingSystem.WINDOWS, "Code.exe",
                    List.of(new InstallPlace("LOCALAPPDATA", "Programs/Microsoft VS Code/Code.exe")),
                    MICROSOFT_SOURCES,
                    Optional.of("Windows 11, Visual Studio Code version not recorded, date not recorded")),
            new ProgramEntry(Ide.INTELLIJ, OperatingSystem.MAC, "idea",
                    List.of(new InstallPlace("/Applications", "IntelliJ IDEA*/Contents/MacOS/idea"),
                            new InstallPlace("HOME", "Applications/IntelliJ IDEA*/Contents/MacOS/idea")),
                    JETBRAINS_PAGES, Optional.empty()),
            new ProgramEntry(Ide.VSCODE, OperatingSystem.MAC, "Code",
                    List.of(new InstallPlace("/Applications", MAC_VISUAL_STUDIO_CODE + "Code"),
                            new InstallPlace("HOME", "Applications/" + MAC_VISUAL_STUDIO_CODE + "Code")),
                    MICROSOFT_MAC_PAGES, Optional.empty()),
            // Older builds of Visual Studio Code for macOS named the same program "Electron".
            new ProgramEntry(Ide.VSCODE, OperatingSystem.MAC, "Electron",
                    List.of(new InstallPlace("/Applications", MAC_VISUAL_STUDIO_CODE + "Electron"),
                            new InstallPlace("HOME", "Applications/" + MAC_VISUAL_STUDIO_CODE + "Electron")),
                    MICROSOFT_MAC_PAGES, Optional.empty()),
            new ProgramEntry(Ide.INTELLIJ, OperatingSystem.LINUX, "idea",
                    List.of(new InstallPlace("/opt", "idea*/bin/idea"),
                            new InstallPlace("HOME", ".local/share/JetBrains/Toolbox/apps/intellij-idea*/bin/idea")),
                    JETBRAINS_PAGES, Optional.empty()),
            new ProgramEntry(Ide.VSCODE, OperatingSystem.LINUX, "code",
                    List.of(new InstallPlace("/usr/share", "code/code")),
                    MICROSOFT_LINUX_PAGES, Optional.empty()));

    private IdeTable() {
    }
}
