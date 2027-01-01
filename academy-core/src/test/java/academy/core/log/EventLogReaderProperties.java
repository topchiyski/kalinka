package academy.core.log;

import academy.core.event.Event;
import academy.testkit.EventBuilder;
import academy.testkit.TestCase;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TEST-CONDITION-LOG-09: for any mix of valid and invalid lines, the reader returns exactly the valid events,
 * in order, and never throws. jqwik does not inject {@code @TempDir} into property methods
 * (checked with a spike), so each try creates and deletes its own temporary folder.
 */
class EventLogReaderProperties {

    /** One generated line: its text, and whether the reader must return it and warn about it. */
    record LogLine(String text, String id, Kind kind) {
        boolean valid() {
            return kind == Kind.VALID;
        }
    }

    enum Kind {
        VALID(false), GARBAGE(true), TRUNCATED_JSON(true), MISSING_ID(true), NEWER_VERSION(true), UNKNOWN_TYPE(false), BLANK(false);

        final boolean warns;

        Kind(boolean warns) {
            this.warns = warns;
        }
    }

    /** A log file: lines, CRLF or LF, an optional BOM, and an optional incomplete tail. */
    record Log(List<LogLine> lines, boolean crlf, boolean bom, String incompleteTail) {
    }

    @Property(tries = 300)
    @TestCase("TEST-CONDITION-LOG-09")
    void readerKeepsExactlyTheValidLinesInOrderAndNeverThrows(@ForAll("logs") Log log) throws IOException {
        Path home = Files.createTempDirectory("academy-el09-");
        try {
            String newline = log.crlf() ? "\r\n" : "\n";
            StringBuilder text = new StringBuilder(log.bom() ? "﻿" : "");
            log.lines().forEach(line -> text.append(line.text()).append(newline));
            text.append(log.incompleteTail());
            Files.writeString(home.resolve("events.jsonl"), text.toString(), StandardCharsets.UTF_8);
            List<String> warnings = new ArrayList<>();

            ReadResult result = new EventLogReader(home, warnings::add).readFrom(0);

            assertThat(result.events()).extracting(Event::id)
                    .containsExactlyElementsOf(log.lines().stream().filter(LogLine::valid).map(LogLine::id).toList());
            long expectedWarnings = log.lines().stream().filter(line -> line.kind().warns).count()
                    + (log.incompleteTail().isBlank() ? 0 : 1);
            assertThat(warnings).hasSize((int) expectedWarnings);
            assertThat(result.unknownTypeLines())
                    .isEqualTo((int) log.lines().stream().filter(line -> line.kind() == Kind.UNKNOWN_TYPE).count());
            long fileSize = Files.size(home.resolve("events.jsonl"));
            assertThat(result.nextOffset()).isEqualTo(fileSize - log.incompleteTail().getBytes(StandardCharsets.UTF_8).length);
        } finally {
            deleteTree(home);
        }
    }

    @Provide
    Arbitrary<Log> logs() {
        Arbitrary<List<LogLine>> lines = line().list().ofMaxSize(25);
        Arbitrary<String> tail = Arbitraries.oneOf(Arbitraries.just(""),
                validLine().map(line -> line.text().substring(0, line.text().length() / 2)), garbage());
        return Combinators.combine(lines, Arbitraries.of(true, false), Arbitraries.of(true, false), tail).as(Log::new);
    }

    Arbitrary<LogLine> line() {
        return Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(5, validLine()),
                net.jqwik.api.Tuple.of(1, garbage().map(text -> new LogLine(text, null, Kind.GARBAGE))),
                net.jqwik.api.Tuple.of(1, validLine().flatMap(line -> Arbitraries.integers().between(1, line.text().length() - 1)
                        .map(cut -> new LogLine(line.text().substring(0, cut), null, Kind.TRUNCATED_JSON)))),
                net.jqwik.api.Tuple.of(1, Arbitraries.just(0).map(_ -> new LogLine(EventBuilder.planSet().without("id").json(), null, Kind.MISSING_ID))),
                net.jqwik.api.Tuple.of(1, Arbitraries.integers().between(2, 99).map(version -> new LogLine(EventBuilder.lessonViewed("i").version(version).json(), null, Kind.NEWER_VERSION))),
                net.jqwik.api.Tuple.of(1, Arbitraries.of("badge.awarded", "fixture.header", "x").map(type -> new LogLine(EventBuilder.ofType(type).json(), null, Kind.UNKNOWN_TYPE))),
                net.jqwik.api.Tuple.of(1, Arbitraries.of("", " ", "\t")
                        .map(blank -> new LogLine(blank, null, Kind.BLANK))));
    }

    Arbitrary<LogLine> validLine() {
        Arbitrary<String> item = Arbitraries.strings().withCharRange('a', 'z').withChars('.', ' ', 'ж', '"', '\\').ofMinLength(1).ofMaxLength(20)
                .filter(text -> !text.isBlank());
        Arbitrary<EventBuilder> builder = Arbitraries.oneOf(
                item.map(EventBuilder::testFinished),
                Combinators.combine(item, Arbitraries.of("CAUGHT", "ESCAPED", "ERRORED"), Arbitraries.of(true, false))
                        .as((name, verdict, hidden) ->
                                EventBuilder.testFinished(name).bug("bug-" + name, verdict, hidden, hidden ? null : "hint " + name)),
                item.map(EventBuilder::lessonViewed),
                Arbitraries.just(0).map(_ -> EventBuilder.planSet()),
                Arbitraries.just(0).map(_ -> EventBuilder.progressReset()),
                item.map(name -> EventBuilder.planSet().with("unknownField", name)));
        return builder.map(event -> new LogLine(event.json(), event.id(), Kind.VALID));
    }

    /** Text that is never JSON (it starts with a letter) and holds no line end. */
    Arbitrary<String> garbage() {
        return Arbitraries.strings().ofMinLength(0).ofMaxLength(40)
                .map(text -> "g" + text.replace("\n", " ").replace("\r", " "));
    }

    static void deleteTree(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
