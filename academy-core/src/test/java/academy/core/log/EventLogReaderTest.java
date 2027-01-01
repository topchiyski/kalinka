package academy.core.log;

import academy.core.LogCapture;
import academy.core.event.Event;
import academy.core.event.Events;
import academy.core.event.LessonViewed;
import academy.core.redact.Redactor;
import academy.testkit.EventBuilder;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * "Format and tolerant reader" of docs/testing/test-design/event-log-and-home.md, TEST-CONDITION-LOG-02 to
 * TEST-CONDITION-LOG-08.
 */
class EventLogReaderTest {

    @TempDir
    Path home;

    final List<String> warnings = new ArrayList<>();

    EventLogReader reader() {
        return new EventLogReader(home, warnings::add);
    }

    Path file() {
        return home.resolve("events.jsonl");
    }

    void write(String text) throws IOException {
        Files.writeString(file(), text, StandardCharsets.UTF_8);
    }

    static String lines(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    static List<String> ids(List<Event> events) {
        return events.stream().map(Event::id).toList();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-02")
    void aCorruptLineIsSkippedWithOneWarningNamingItsLineNumber() throws IOException {
        EventBuilder viewed = EventBuilder.lessonViewed("rest-assured/01-first-request/theory-1");
        EventBuilder plan = EventBuilder.planSet();
        EventBuilder reset = EventBuilder.progressReset();
        write(lines(viewed.json(), plan.json(), "{\"v\":1,\"id\":\"broken\",\"ty", reset.json()));

        List<Event> events = reader().readAll();

        assertThat(ids(events)).containsExactly(viewed.id(), plan.id(), reset.id());
        assertThat(warnings).singleElement().asString().contains("line 3").contains("corrupt");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-02")
    void aLineWithoutIdOrWithoutVIsCorrupt() throws IOException {
        EventBuilder valid = EventBuilder.planSet();
        write(lines(EventBuilder.planSet().without("id").json(), valid.json(),
                EventBuilder.planSet().without("v").json()));

        assertThat(ids(reader().readAll())).containsExactly(valid.id());
        assertThat(warnings).hasSize(2);
        assertThat(warnings.get(0)).contains("line 1").contains("missing id");
        assertThat(warnings.get(1)).contains("line 3").contains("v");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-03")
    void anIncompleteLastLineIsSkippedAndTheNextAppendStartsOnANewLine() throws IOException {
        EventBuilder viewed = EventBuilder.lessonViewed("rest-assured/01-first-request/theory-1");
        EventBuilder plan = EventBuilder.planSet();
        String crashed = "{\"v\":1,\"id\":\"crashed\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"type\":\"te";
        write(lines(viewed.json(), plan.json()) + crashed);

        assertThat(ids(reader().readAll())).containsExactly(viewed.id(), plan.id());
        assertThat(warnings).singleElement().asString().contains("line 3").contains("incomplete");

        warnings.clear();
        LessonViewed next = Events.lessonViewed("rest-assured/02-response-bodies/theory-1");
        AppendResult result = new EventLog(home, Duration.ofSeconds(2), warnings::add, new Redactor("/nobody")).append(next);

        assertThat(result).isEqualTo(AppendResult.WRITTEN);
        assertThat(Files.readString(file())).startsWith(lines(viewed.json(), plan.json()) + crashed + "\n{");
        List<Event> afterAppend = reader().readAll();
        assertThat(ids(afterAppend)).containsExactly(viewed.id(), plan.id(), next.id());
        assertThat(afterAppend.getLast()).isEqualTo(next);
        assertThat(warnings).singleElement().asString().contains("line 3").contains("corrupt");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-03")
    void readFromStopsBeforeAnIncompleteLastLineAndReadsItOnceComplete() throws IOException {
        EventBuilder plan = EventBuilder.planSet();
        EventBuilder viewed = EventBuilder.lessonViewed("rest-assured/01-first-request/theory-1");
        String full = viewed.json();
        write(lines(plan.json()) + full.substring(0, 20));

        ReadResult first = reader().readFrom(0);

        long completeBytes = lines(plan.json()).getBytes(StandardCharsets.UTF_8).length;
        assertThat(ids(first.events())).containsExactly(plan.id());
        assertThat(first.nextOffset()).isEqualTo(completeBytes);
        assertThat(warnings).singleElement().asString().contains("line 2");

        Files.writeString(file(), full.substring(20) + "\n", StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        ReadResult second = reader().readFrom(first.nextOffset());

        assertThat(ids(second.events())).containsExactly(viewed.id());
        assertThat(second.nextOffset()).isEqualTo(Files.size(file()));
        assertThat(reader().readFrom(second.nextOffset())).isEqualTo(new ReadResult(List.of(), second.nextOffset(), 0));
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-04")
    void anUnknownTypeIsSkippedSilentlyAndCountedInTheDebugLog() throws IOException {
        EventBuilder plan = EventBuilder.planSet();
        EventBuilder reset = EventBuilder.progressReset();
        write(lines(plan.json(), EventBuilder.ofType("badge.awarded").with("badge", "first-green").json(),
                reset.json()));

        try (LogCapture debug = new LogCapture()) {
            ReadResult result = reader().readFrom(0);

            assertThat(ids(result.events())).containsExactly(plan.id(), reset.id());
            assertThat(result.unknownTypeLines()).isEqualTo(1);
            assertThat(warnings).isEmpty();
            assertThat(debug.messages()).singleElement().asString()
                    .startsWith("FINE skipped 1 line(s) of unknown type in").contains(file().toString());
        }
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-05")
    void anUnknownExtraFieldIsIgnoredAndKnownFieldsAreRead() throws IOException {
        LessonViewed event = Events.lessonViewed("rest-assured/04-creating-resources/example-1");
        String line = academy.core.event.EventJson.write(event).replace("{\"v\":1,", "{\"v\":1,\"futureField\":{\"x\":[1,2]},")
                .replace("}", ",\"another\":true}");
        write(lines(line));

        assertThat(reader().readAll()).containsExactly(event);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-06")
    void aHigherVersionIsSkippedWithAWarningNamingTheVersionAndReadingContinues() throws IOException {
        EventBuilder plan = EventBuilder.planSet();
        EventBuilder viewed = EventBuilder.lessonViewed("rest-assured/01-first-request/theory-1");
        write(lines(plan.json(), EventBuilder.planSet().version(2).json(), viewed.json()));

        assertThat(ids(reader().readAll())).containsExactly(plan.id(), viewed.id());
        assertThat(warnings).singleElement().asString().contains("v=2").contains("line 2");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-07")
    void aMissingFileReadsAsEmptyAndCreatesNothing() throws IOException {
        Path notYet = home.resolve("profiles").resolve("default");
        EventLogReader reader = new EventLogReader(notYet, warnings::add);

        assertThat(reader.readAll()).isEmpty();
        assertThat(reader.readFrom(0)).isEqualTo(new ReadResult(List.of(), 0, 0));
        assertThat(Files.exists(notYet)).isFalse();
        assertThat(warnings).isEmpty();

        assertThat(new EventLog(notYet, Duration.ofSeconds(2), warnings::add, new Redactor("/nobody"))
                .append(Events.planSet())).isEqualTo(AppendResult.WRITTEN);
        assertThat(Files.exists(notYet.resolve("events.jsonl"))).as("created by the first write").isTrue();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-07")
    void anEmptyFileReadsAsEmpty() throws IOException {
        write("");

        assertThat(reader().readAll()).isEmpty();
        assertThat(Files.size(file())).isZero();
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-08")
    void crlfLineEndsAndAUtf8BomReadLikeLfWithoutBom() throws IOException {
        List<String> json = List.of(EventBuilder.lessonViewed("rest-assured/01-first-request/theory-1").json(),
                EventBuilder.planSet().json(),
                EventBuilder.testFinished("rest-assured/01-first-request/exercise-1")
                        .bug("bug-a", "CAUGHT", false, null).json());
        write(String.join("\n", json) + "\n");
        List<Event> plain = reader().readAll();

        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] crlf = (String.join("\r\n", json) + "\r\n").getBytes(StandardCharsets.UTF_8);
        Files.write(file(), concat(bom, crlf));
        List<Event> windows = reader().readAll();

        assertThat(plain).hasSize(3);
        assertThat(windows).isEqualTo(plain);
        assertThat(warnings).isEmpty();
    }

    @Test
    void theDamagedFixtureGivesTheTwoValidEventsAndThreeWarnings() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/logs/v1-damaged.jsonl")) {
            assertThat(in).isNotNull();
            Files.write(file(), in.readAllBytes());
        }

        ReadResult result = reader().readFrom(0);

        assertThat(ids(result.events())).containsExactly("0f0e5a1c-7b1d-4c55-9a51-1f3c2a000011", "0f0e5a1c-7b1d-4c55-9a51-1f3c2a000015");
        assertThat(result.unknownTypeLines()).as("header and badge.awarded").isEqualTo(2);
        assertThat(warnings).hasSize(3);
        assertThat(warnings.get(0)).contains("corrupt line 3");
        assertThat(warnings.get(1)).contains("line 5").contains("v=2");
        assertThat(warnings.get(2)).contains("line 7").contains("incomplete");
    }

    @Test
    void readFromAMiddleOffsetNumbersLinesFromTheStartOfTheFile() throws IOException {
        String first = lines(EventBuilder.planSet().json(), EventBuilder.planSet().json());
        write(first + lines("not json"));

        ReadResult result = reader().readFrom(first.getBytes(StandardCharsets.UTF_8).length);

        assertThat(result.events()).isEmpty();
        assertThat(warnings).singleElement().asString().contains("line 3");
    }

    @Test
    void lineNumbersAfterAnOffsetDoNotCountTheByteAtTheOffset() throws IOException {
        String first = lines(EventBuilder.planSet().json());
        write(first + "\n" + lines("not json"));

        reader().readFrom(first.getBytes(StandardCharsets.UTF_8).length);

        assertThat(warnings).singleElement().asString().contains("corrupt line 3 ");
    }

    @Test
    void noDebugLineWhenNothingWasSkipped() throws IOException {
        write(lines(EventBuilder.planSet().json()));

        try (LogCapture debug = new LogCapture()) {
            assertThat(reader().readFrom(0).unknownTypeLines()).isZero();
            assertThat(debug.messages()).isEmpty();
        }
    }

    @Test
    void blankLinesAreSkippedWithoutWarning() throws IOException {
        EventBuilder plan = EventBuilder.planSet();
        write("\n" + plan.json() + "\n\r\n   \n");

        assertThat(ids(reader().readAll())).containsExactly(plan.id());
        assertThat(warnings).isEmpty();
    }

    @Test
    void aBomIsOnlySkippedAtTheStartOfTheFile() throws IOException {
        EventBuilder beforeBom = EventBuilder.planSet();
        EventBuilder afterBom = EventBuilder.planSet();
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] first = (beforeBom.json() + "\n").getBytes(StandardCharsets.UTF_8);
        Files.write(file(), concat(concat(first, bom), (afterBom.json() + "\n").getBytes(StandardCharsets.UTF_8)));

        assertThat(ids(reader().readAll())).containsExactly(beforeBom.id());
        assertThat(warnings).singleElement().asString().contains("line 2");
    }

    @Test
    void anOffsetPastTheEndReturnsNothingAndKeepsTheOffset() throws IOException {
        write(lines(EventBuilder.planSet().json()));

        assertThat(reader().readFrom(10_000)).isEqualTo(new ReadResult(List.of(), 10_000, 0));
        assertThatThrownBy(() -> reader().readFrom(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aWhitespaceOnlyIncompleteTailGivesNoWarning() throws IOException {
        EventBuilder plan = EventBuilder.planSet();
        write(lines(plan.json()) + "  ");

        ReadResult result = reader().readFrom(0);

        assertThat(ids(result.events())).containsExactly(plan.id());
        assertThat(result.nextOffset()).isEqualTo(Files.size(file()) - 2);
        assertThat(warnings).isEmpty();
    }

    @Test
    void ioFailuresSurfaceAsUncheckedIoException() throws IOException {
        Files.createDirectories(file());

        assertThatThrownBy(() -> reader().readAll()).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void theReaderUsesTheEventsFileInTheHome() {
        assertThat(reader().file()).isEqualTo(file().toAbsolutePath().normalize());
        assertThat(new EventLogReader(home).file()).isEqualTo(file().toAbsolutePath().normalize());
    }

    static byte[] concat(byte[] head, byte[] tail) {
        byte[] out = new byte[head.length + tail.length];
        System.arraycopy(head, 0, out, 0, head.length);
        System.arraycopy(tail, 0, out, head.length, tail.length);
        return out;
    }
}
