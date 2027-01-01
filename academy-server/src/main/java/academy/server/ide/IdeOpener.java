package academy.server.ide;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * Opens a course file at a line in an IDE, one request at a time: the course, then the path checks, then the IDE
 * the finder chooses, then the launch. Every request gets one log line, with no absolute path and no home path in it.
 */
public final class IdeOpener {

    private static final String NOT_CHECKED = "(not checked)";

    private final CourseFolder courses;
    private final IdeFinder finder;
    private final Launcher launcher;
    private final String home;
    private final Consumer<String> log;
    private final ReentrantLock oneAtATime = new ReentrantLock();

    IdeOpener(CourseFolder courses, IdeFinder finder, Launcher launcher, Path home, Consumer<String> log) {
        this.courses = courses;
        this.finder = finder;
        this.launcher = launcher;
        this.home = home.toString();
        this.log = log;
    }

    /**
     * Opens the requested course file at its line, or answers why not; a second request while one runs is answered
     * busy.
     */
    public OpenAnswer open(OpenRequest request) {
        if (!oneAtATime.tryLock()) {
            return logged(OpenAnswer.refused(Reason.BUSY), NOT_CHECKED);
        }
        try {
            return openAlone(request);
        } finally {
            oneAtATime.unlock();
        }
    }

    private OpenAnswer openAlone(OpenRequest request) {
        Optional<Path> course = courses.folderOf(request.course());
        if (course.isEmpty()) {
            return logged(OpenAnswer.refused(Reason.NOT_A_COURSE), NOT_CHECKED);
        }
        return switch (CoursePathCheck.check(course.get(), request.file(), request.line())) {
            case Refusal refusal -> logged(OpenAnswer.refused(refusal.reason()), NOT_CHECKED);
            case OpenableFile file -> logged(launch(request, course.get(), file), file.relativePath());
        };
    }

    private OpenAnswer launch(OpenRequest request, Path course, OpenableFile file) {
        Optional<Ide> named = request.ide().flatMap(Ide::withId);
        if (request.ide().isPresent() && named.isEmpty()) {
            return OpenAnswer.noIde(file);
        }
        Optional<FoundIde> found = finder.choose(named);
        if (found.isEmpty()) {
            return OpenAnswer.noIde(file);
        }
        Ide ide = found.get().ide();
        LaunchOutcome outcome = launcher.launch(found.get().program(), ide.arguments(file.path(), file.line()), course);
        return OpenAnswer.launched(outcome, ide, file);
    }

    private OpenAnswer logged(OpenAnswer answer, String relativePath) {
        log.accept("open in IDE: result " + answer.result() + ", reason " + answer.reason().orElse("none") + ", IDE "
                + answer.ide() + ", file " + safe(relativePath));
        return answer;
    }

    private String safe(String text) {
        // As LocalhostGuardFilter.forLog: no character outside printable ASCII, so a value cannot forge a log line.
        String withoutHome = home.isBlank() ? text : text.replace(home, "~");
        return withoutHome.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
