package academy.core.home;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TEST-CONDITION-HOME-09: paths with spaces, non-ASCII characters (Cyrillic included) and, on Windows, either
 * separator resolve to the same normalized absolute path on every run, from every source.
 */
class AcademyHomeResolverProperties {

    static final boolean WINDOWS = System.getProperty("os.name").toLowerCase().startsWith("windows");
    static final Path BASE = Path.of(System.getProperty("java.io.tmpdir"), "academy-hr09 база").toAbsolutePath().normalize();

    enum Source { SYSTEM_PROPERTY, ENVIRONMENT, LOCAL_PROPERTIES }

    /**
     * A generated home: the segments it names, plus "." and "x/.." noise that normalization
     * removes, and one separator choice per join.
     */
    record Home(List<String> segments, List<Boolean> noise, List<Boolean> backslash, Source source) {

        Path expected() {
            Path path = BASE;
            for (String segment : segments) {
                path = path.resolve(segment);
            }
            return path;
        }

        /** The value as a learner might write it, with noise and the chosen separators. */
        String value(boolean forceForward, boolean forceBack) {
            StringBuilder sb = new StringBuilder(BASE.toString());
            for (int index = 0; index < segments.size(); index++) {
                if (noise.get(index)) {
                    sb.append(sep(index, forceForward, forceBack)).append('.')
                            .append(sep(index, forceForward, forceBack))
                            .append("skip").append(sep(index, forceForward, forceBack)).append("..");
                }
                sb.append(sep(index, forceForward, forceBack)).append(segments.get(index));
            }
            return sb.toString();
        }

        // The flags stay: they pick the separators a home is written with, one call per form the property checks.
        private char sep(int index, boolean forceForward, boolean forceBack) {
            if (!WINDOWS || forceForward) {
                return '/';
            }
            return forceBack || backslash.get(index) ? '\\' : '/';
        }
    }

    @Property(tries = 300)
    @TestCase("TEST-CONDITION-HOME-09")
    void pathsResolveToTheSameNormalizedAbsolutePathOnEveryRun(@ForAll("homes") Home home) throws IOException {
        Path repo = Files.createTempDirectory("academy-hr09-repo-");
        try {
            Files.createDirectories(repo.resolve(".mvn"));
            List<String> warnings = new ArrayList<>();

            AcademyHome first = resolve(home, home.value(false, false), repo, warnings);
            AcademyHome second = resolve(home, home.value(false, false), repo, warnings);

            assertThat(first.path()).isEqualTo(home.expected());
            assertThat(first.path().isAbsolute()).isTrue();
            assertThat(first.path()).isEqualTo(first.path().normalize());
            assertThat(second).isEqualTo(first);
            assertThat(first.path().getFileName().toString()).isEqualTo(home.segments().getLast());
            assertThat(first.source().name()).isEqualTo(home.source().name());
            assertThat(warnings).isEmpty();
            if (WINDOWS) {
                assertThat(resolve(home, home.value(true, false), repo, warnings).path())
                        .isEqualTo(resolve(home, home.value(false, true), repo, warnings).path())
                        .isEqualTo(first.path());
            }
        } finally {
            try (Stream<Path> walk = Files.walk(repo)) {
                for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    static AcademyHome resolve(Home home, String value, Path repo, List<String> warnings) throws IOException {
        Map<String, String> properties = new HashMap<>();
        Map<String, String> environment = new HashMap<>();
        switch (home.source()) {
            case SYSTEM_PROPERTY -> properties.put(AcademyHomeResolver.PROPERTY, value);
            case ENVIRONMENT -> environment.put(AcademyHomeResolver.ENVIRONMENT_VARIABLE, value);
            case LOCAL_PROPERTIES -> Files.writeString(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES),
                    "academy.home=" + value.replace("\\", "\\\\") + "\n", StandardCharsets.UTF_8);
        }
        AcademyHomeResolver.Inputs inputs = new AcademyHomeResolver.Inputs(properties::get, environment::get, repo, repo.resolve("user"));
        return new AcademyHomeResolver(inputs, warnings::add).resolve();
    }

    @Provide
    Arbitrary<Home> homes() {
        Arbitrary<String> segment = Combinators.combine(
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('А', 'я').ofLength(1),
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('А', 'я').withChars(' ', '-', '_', '0', '9')
                        .ofMaxLength(10),
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('А', 'я').ofLength(1))
                .as((first, middle, last) -> first + middle + last);
        return Arbitraries.integers().between(1, 4).flatMap(count -> Combinators.combine(
                segment.list().ofSize(count),
                Arbitraries.of(true, false).list().ofSize(count),
                Arbitraries.of(true, false).list().ofSize(count),
                Arbitraries.of(Source.class)).as(Home::new));
    }
}
