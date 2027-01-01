package academy.server.clip;

import academy.server.catalog.LessonCatalog;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reading a course's clip list. A clip that breaks a rule is left out with one warning that says why, and the list in
 * this repository breaks none.
 */
class ClipListTest {

    private static final String THEORY = "rest-assured/01-first-request/theory-1";
    private static final String CHECKSUM = "0123456789abcdef".repeat(4);
    private static final String RELEASE = "clips-2027-01-04";
    private static final String CAPTIONS = "WEBVTT\n\n00:00.000 --> 00:02.000\nA good question has a wrong answer.\n";
    private static final String LESSON = """
            ---
            id: rest-assured/01-first-request
            course: rest-assured
            order: 1
            title: The status code that lies
            claim: I can tell the right answer from a wrong status code.
            items:
              - { id: rest-assured/01-first-request/real-incident-1, type: real-incident }
              - { id: rest-assured/01-first-request/theory-1, type: theory }
              - { id: rest-assured/01-first-request/example-1, type: example }
              - { id: rest-assured/01-first-request/example-2, type: example }
              - { id: rest-assured/01-first-request/exercise-1, type: exercise }
            ---
            """;

    @TempDir
    Path clone;

    private final List<String> warnings = new ArrayList<>();
    private Path course;

    @BeforeEach
    void aCourseWithOneLesson() throws IOException {
        course = clone.resolve("courses").resolve("api-rest-assured");
        Files.createDirectories(clone.resolve(".mvn"));
        Files.createDirectories(course.resolve(ClipList.FOLDER));
        Files.writeString(course.resolve("lessons").resolve("01-first-request.md"), LESSON);
    }

    /** The list in this repository breaks no rule, so a broken entry can never be merged. */
    @Test
    void theListInThisRepositoryBreaksNoRule() {
        LessonCatalog catalog = LessonCatalog.read(RepoRoot.find(), warnings::add);
        Path realCourse = RepoRoot.find().resolve("courses").resolve("api-rest-assured");

        ClipList.read(catalog, _ -> Optional.of(realCourse), warnings::add);

        assertThat(Files.isRegularFile(realCourse.resolve(ClipList.FOLDER).resolve(ClipList.FILE)))
                .as("control: the course has its list").isTrue();
        assertThat(warnings).as("what the course's own list does wrong").isEmpty();
    }

    /** Every lesson of the course has a clip, so no learner meets a lesson that was left out. */
    @TestCase("TEST-CONDITION-FRONTEND-33")
    @Test
    void everyLessonHasAClip() {
        LessonCatalog catalog = LessonCatalog.read(RepoRoot.find(), warnings::add);
        Path realCourse = RepoRoot.find().resolve("courses").resolve("api-rest-assured");

        ClipList clips = ClipList.read(catalog, _ -> Optional.of(realCourse), warnings::add);

        assertThat(catalog.lessons()).as("control: the course has its lessons").isNotEmpty();
        assertThat(catalog.lessons().stream().filter(lesson -> clips.of(lesson).isEmpty()).toList())
                .as("the lessons with no clip").isEmpty();
    }

    /** A clip is read with its facts from the list and its words from the captions beside it. */
    @Test
    void aClipIsReadWithItsWords() throws IOException {
        captionsOf("01-first-request-theory-1-v2");

        List<Clip> clips = read(entry(THEORY, "2", "50", "4200000", CHECKSUM));

        assertThat(warnings).as("a clip that keeps every rule gives no warning").isEmpty();
        assertThat(clips).as("the clip, field by field").containsExactly(new Clip(THEORY, "theory", 2, 50, 4_200_000,
                CHECKSUM, RELEASE, new Captions(CAPTIONS, "A good question has a wrong answer.")));
    }

    /** Both addresses of a clip name its course, its lesson, its step and its version. */
    @Test
    void theAddressesFollowFromTheClip() throws IOException {
        captionsOf("01-first-request-theory-1-v2");

        Clip clip = read(entry(THEORY, "2", "50", "4200000", CHECKSUM)).getFirst();

        assertThat(clip.videoAddress()).as("the video's address")
                .isEqualTo("/clips/rest-assured/01-first-request-theory-1-v2.mp4");
        assertThat(clip.captionsAddress()).as("the captions' address")
                .isEqualTo("/clips/rest-assured/01-first-request-theory-1-v2.vtt");
    }

    /** An entry that breaks a rule is left out, and the warning says which rule. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "an item of no lesson,        rest-assured/01-first-request/theory-9,   1, 50, 4200000, true,  no lesson has",
        "an exercise,                 rest-assured/01-first-request/exercise-1, 1, 50, 4200000, true,  is of type",
        "an item that climbs folders, rest-assured/../theory-1,                 1, 50, 4200000, true,  its item",
        "a version of zero,           rest-assured/01-first-request/theory-1,   0, 50, 4200000, true,  its version",
        "a length that is no number,  rest-assured/01-first-request/theory-1,   1, x,  4200000, true,  its seconds",
        "a file of more than 50 MB,   rest-assured/01-first-request/theory-1,   1, 50, 50000001, true, its bytes",
        "a checksum of another shape, rest-assured/01-first-request/theory-1,   1, 50, 4200000, false, its sha256"
    })
    void anEntryThatBreaksARuleIsLeftOut(String rule, String item, String version, String seconds, String bytes,
                                         boolean checksum, String reason) throws IOException {
        captionsOf("01-first-request-theory-1-v1");

        List<Clip> clips = read(entry(item, version, seconds, bytes, checksum ? CHECKSUM : "ABC"));

        assertThat(clips).as("%s: no clip", rule).isEmpty();
        assertThat(warnings).as("%s: one warning", rule).hasSize(1);
        assertThat(warnings.getFirst()).as("%s: the warning names the rule", rule).contains(reason);
    }

    /** A release tag that is no clips tag, or that could lead out of the release's address, leaves the clip out. */
    @TestCase("TEST-CONDITION-JOBS-07")
    @ParameterizedTest
    @CsvSource({"v1.0.0", "clips-", "clips-2027/../v1.0.0", "https://attacker.example", "''"})
    void aReleaseThatIsNoClipsTagIsLeftOut(String release) throws IOException {
        captionsOf("01-first-request-theory-1-v1");

        List<Clip> clips = read(entry(THEORY, "1", "50", "4200000", CHECKSUM).replace(RELEASE, release));

        assertThat(clips).as("release: %s", release).isEmpty();
        assertThat(warnings).as("one warning").hasSize(1);
        assertThat(warnings.getFirst()).as("the warning names the rule").contains("its release");
    }

    /** A video file of exactly 50 MB is the largest one a list may name. */
    @Test
    void theLargestFileIsAccepted() throws IOException {
        captionsOf("01-first-request-theory-1-v1");

        List<Clip> clips = read(entry(THEORY, "1", "50", "50000000", CHECKSUM));

        assertThat(clips).extracting(Clip::bytes).as("the size at the limit").containsExactly(50_000_000L);
    }

    /** A list names items of its own course only. */
    @Test
    void anItemOfAnotherCourseIsLeftOut() throws IOException {
        Path other = Files.createDirectories(clone.resolve("courses").resolve("other").resolve("lessons"));
        Files.writeString(other.resolve("01-first-request.md"), LESSON.replace("rest-assured", "other"));
        captionsOf("01-first-request-theory-1-v1");
        Files.writeString(course.resolve(ClipList.FOLDER).resolve(ClipList.FILE),
                "clips:\n" + entry("other/01-first-request/theory-1", "1", "50", "4200000", CHECKSUM));

        ClipList clips = ClipList.read(LessonCatalog.read(clone, warnings::add),
                name -> name.equals("rest-assured") ? Optional.of(course) : Optional.empty(), warnings::add);

        assertThat(clips.clips()).as("the other course's item in this course's list").isEmpty();
        assertThat(warnings).as("one warning").hasSize(1);
    }

    /** A clip without its captions is left out: no clip plays for a learner who cannot hear it. */
    @Test
    void aClipWithoutCaptionsIsLeftOut() throws IOException {
        List<Clip> clips = read(entry(THEORY, "1", "50", "4200000", CHECKSUM));

        assertThat(clips).as("no captions file beside the list").isEmpty();
        assertThat(warnings).as("one warning").hasSize(1);
    }

    /** A second clip for one step is left out, and the first one stays. */
    @Test
    void aSecondClipForOneStepIsLeftOut() throws IOException {
        captionsOf("01-first-request-theory-1-v1");
        captionsOf("01-first-request-theory-1-v2");

        List<Clip> clips = read(entry(THEORY, "1", "50", "4200000", CHECKSUM),
                entry(THEORY, "2", "50", "4200000", CHECKSUM));

        assertThat(clips).extracting(Clip::version).as("the versions that were read").containsExactly(1);
        assertThat(warnings).as("one warning").hasSize(1);
    }

    /** A lesson has at most three clips. */
    @Test
    void aFourthClipOfALessonIsLeftOut() throws IOException {
        List<String> entries = new ArrayList<>();
        for (String step : List.of("real-incident-1", "theory-1", "example-1", "example-2")) {
            captionsOf("01-first-request-" + step + "-v1");
            entries.add(entry("rest-assured/01-first-request/" + step, "1", "50", "4200000", CHECKSUM));
        }

        List<Clip> clips = read(entries.toArray(String[]::new));

        assertThat(clips).as("the first three of four").hasSize(3);
        assertThat(warnings).as("one warning").hasSize(1);
    }

    /** One broken entry costs the course only that clip. */
    @Test
    void theOtherClipsAreStillRead() throws IOException {
        captionsOf("01-first-request-theory-1-v1");

        List<Clip> clips = read(entry("rest-assured/01-first-request/theory-9", "1", "50", "4200000", CHECKSUM),
                entry(THEORY, "1", "50", "4200000", CHECKSUM));

        assertThat(clips).extracting(Clip::item).as("the clip after the broken entry").containsExactly(THEORY);
    }

    /** A course with no list has no clip, and that is no mistake. */
    @Test
    void aCourseWithNoListHasNoClip() {
        List<Clip> clips = readTheCourse();

        assertThat(clips).as("no clips.yaml in the course").isEmpty();
        assertThat(warnings).as("a course may have no clips").isEmpty();
    }

    /** A file that is not a list of clips gives no clip and one warning, never a stopped server. */
    @ParameterizedTest
    @CsvSource({"clips: none", "'clips: [ {'", "''"})
    void aFileThatIsNoListGivesNoClip(String text) throws IOException {
        Files.writeString(course.resolve(ClipList.FOLDER).resolve(ClipList.FILE), text);

        assertThat(readTheCourse()).as("clips.yaml holds \"%s\"", text).isEmpty();
        assertThat(warnings).as("one warning").hasSize(1);
    }

    private List<Clip> read(String... entries) throws IOException {
        Files.writeString(course.resolve(ClipList.FOLDER).resolve(ClipList.FILE),
                "clips:\n" + String.join("", entries));
        return readTheCourse();
    }

    private List<Clip> readTheCourse() {
        LessonCatalog catalog = LessonCatalog.read(clone, warnings::add);
        assertThat(catalog.lessons()).as("control: the lesson was read").hasSize(1);
        return ClipList.read(catalog, _ -> Optional.of(course), warnings::add).clips();
    }

    private void captionsOf(String name) throws IOException {
        Files.writeString(course.resolve(ClipList.FOLDER).resolve(name + ".vtt"), CAPTIONS);
    }

    private static String entry(String item, String version, String seconds, String bytes, String sha256) {
        return """
                  - item: %s
                    version: %s
                    seconds: %s
                    bytes: %s
                    sha256: "%s"
                    release: "%s"
                """.formatted(item, version, seconds, bytes, sha256, RELEASE);
    }
}
