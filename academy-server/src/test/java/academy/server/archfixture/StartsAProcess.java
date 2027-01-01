package academy.server.archfixture;

import java.io.IOException;

/** Breaks the process rule: a server class other than the launcher that starts a process. Never run. */
public class StartsAProcess {

    Process start() throws IOException {
        return new ProcessBuilder("idea64.exe", "--line", "1", "Lesson.java").start();
    }
}
