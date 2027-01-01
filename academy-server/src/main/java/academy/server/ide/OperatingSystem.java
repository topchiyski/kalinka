package academy.server.ide;

import java.util.Locale;

/** The operating system the server runs on, which decides the IDE table's rows and how program names compare. */
enum OperatingSystem {

    WINDOWS,
    MAC,
    LINUX;

    static OperatingSystem current() {
        return named(System.getProperty("os.name", ""));
    }

    /** The system an {@code os.name} value names; anything not Windows or macOS counts as Linux. */
    static OperatingSystem named(String systemName) {
        String name = systemName.toLowerCase(Locale.ROOT);
        if (name.startsWith("windows")) {
            return WINDOWS;
        }
        return name.startsWith("mac") ? MAC : LINUX;
    }

    /** Whether two program file names name the same program here: Windows ignores case, the others do not. */
    boolean sameProgramName(String first, String second) {
        return this == WINDOWS ? first.equalsIgnoreCase(second) : first.equals(second);
    }
}
