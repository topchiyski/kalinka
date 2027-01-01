package academy.server.ide;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One row of the IDE table: the program file an IDE runs as on one operating system, where installers put it, and
 * the real click that proved the row. A row no click has proved is used only while the server tries unclicked
 * programs.
 *
 * @param programName  the program's file name, as a running process shows it
 * @param places       the usual install places, tried in order
 * @param source       where the name and the places come from: a click on a real computer, a vendor's page or the
 *                     installed app layout
 * @param provingClick the click that proved this row on its system, in one line: the system and its version, the IDE
 *                     version and the date; empty until a click proves the row
 */
record ProgramEntry(Ide ide, OperatingSystem system, String programName, List<InstallPlace> places, String source,
                    Optional<String> provingClick) {

    ProgramEntry {
        Objects.requireNonNull(ide, "ide");
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(programName, "programName");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(provingClick, "provingClick");
        places = List.copyOf(places);
    }

    /** Whether a real click on this row's system proved it. */
    boolean proved() {
        return provingClick.isPresent();
    }
}
