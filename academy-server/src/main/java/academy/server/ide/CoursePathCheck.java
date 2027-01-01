package academy.server.ide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Decides whether a requested path names a course file the IDE may open, and at which line. The text is checked
 * before the disk is touched: plain segments only, so no absolute path, drive letter, Windows network path, parent
 * segment, encoded character, colon, quote, control character or Windows device name gets through. Then the file's
 * real path, after every link is followed, must lie under the course folder's real path.
 */
final class CoursePathCheck {

    // Windows opens a device for these names, with any extension and in any case.
    private static final Set<String> DEVICE_NAMES = Stream.of(
            Stream.of("CON", "PRN", "AUX", "NUL"),
            IntStream.rangeClosed(1, 9).mapToObj(number -> "COM" + number),
            IntStream.rangeClosed(1, 9).mapToObj(number -> "LPT" + number))
            .flatMap(names -> names).collect(Collectors.toUnmodifiableSet());
    private static final Set<String> OPENABLE_ENDINGS = Set.of(".java", ".md");
    private static final String BUILD_FOLDER = "target";

    private CoursePathCheck() {
    }

    /** The file {@code file} names under {@code courseFolder}, or why the IDE may not open it at {@code line}. */
    static FileCheck check(Path courseFolder, String file, int line) {
        if (!plainRelativePath(file)) {
            return new Refusal(Reason.OUTSIDE_COURSE);
        }
        Path course;
        Path real;
        try {
            course = courseFolder.toRealPath();
            real = courseFolder.resolve(file).toRealPath();
        } catch (IOException missing) {
            return new Refusal(Reason.NO_SUCH_FILE);
        }
        if (!real.startsWith(course) || segments(course.relativize(real)).anyMatch(segment -> segment.startsWith("."))) {
            return new Refusal(Reason.OUTSIDE_COURSE);
        }
        return checkFile(real, segments(course.relativize(real)).collect(Collectors.joining("/")), line);
    }

    private static FileCheck checkFile(Path real, String relativePath, int line) {
        boolean inBuildFolder = Stream.of(relativePath.split("/")).anyMatch(BUILD_FOLDER::equalsIgnoreCase);
        if (!Files.isRegularFile(real) || inBuildFolder || !openableType(real)) {
            return new Refusal(Reason.NOT_ALLOWED_TYPE);
        }
        long lines;
        try {
            lines = lineCount(real);
        } catch (IOException unreadable) {
            return new Refusal(Reason.NO_SUCH_FILE);
        }
        if (line < 1 || line > lines) {
            return new Refusal(Reason.LINE_OUT_OF_RANGE);
        }
        return new OpenableFile(real, relativePath, line);
    }

    private static boolean plainRelativePath(String file) {
        // A leading "/" or a doubled one makes an empty segment, which is refused.
        return !file.isEmpty() && Stream.of(file.split("/", -1)).allMatch(CoursePathCheck::plainSegment);
    }

    private static boolean plainSegment(String segment) {
        if (segment.isEmpty() || segment.startsWith(".") || segment.endsWith(".") || segment.endsWith(" ")) {
            return false;
        }
        return segment.codePoints().allMatch(CoursePathCheck::plainCharacter)
                && !DEVICE_NAMES.contains(deviceStem(segment));
    }

    private static boolean plainCharacter(int character) {
        return Character.isLetterOrDigit(character) || character == ' ' || character == '.' || character == '-'
                || character == '_';
    }

    private static String deviceStem(String segment) {
        // Windows reads a device name followed by an extension, or by spaces and an extension, as the device.
        int dot = segment.indexOf('.');
        String stem = dot < 0 ? segment : segment.substring(0, dot);
        return stem.stripTrailing().toUpperCase(Locale.ROOT);
    }

    private static boolean openableType(Path real) {
        String name = String.valueOf(real.getFileName());
        return OPENABLE_ENDINGS.stream().anyMatch(name::endsWith);
    }

    private static long lineCount(Path real) throws IOException {
        byte[] bytes = Files.readAllBytes(real);
        long newLines = IntStream.range(0, bytes.length).filter(index -> bytes[index] == '\n').count();
        boolean lastLineUnended = bytes.length > 0 && bytes[bytes.length - 1] != '\n';
        return lastLineUnended ? newLines + 1 : newLines;
    }

    private static Stream<String> segments(Path relative) {
        return StreamSupport.stream(relative.spliterator(), false).map(Path::toString);
    }
}
