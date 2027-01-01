package academy.testkit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every Maven profile a workflow asks for with {@code -P} exists in the root pom or one of its
 * modules. Maven 3.9 only warns about an unknown profile, so a misspelled name would silently
 * run the wrong build in CI (this happened once). The fixture under
 * {@code workflow-fixtures/misspelled} proves the check fails.
 */
class WorkflowProfilesTest {

    static final String FIXTURE = "academy-testkit/src/test/resources/workflow-fixtures/misspelled";
    static final Pattern MODULE = Pattern.compile("<module>\\s*([^<\\s]+)\\s*</module>");
    static final Pattern PROFILE_ID = Pattern.compile("<profile>\\s*(?:<!--.*?-->\\s*)*<id>\\s*([^<\\s]+)\\s*</id>",
            Pattern.DOTALL);
    static final Pattern PROFILE_FLAG = Pattern.compile("(?<=\\s)-P\\s*([A-Za-z0-9_.,!?-]+)");

    @Test
    void everyWorkflowProfileExistsInAPom() {
        Path root = RepoRoot.find();
        assertThat(profilesRequested(root)).as("profiles requested by the workflows").isNotEmpty();
        assertThat(unknownProfiles(root)).as("-P names in .github/workflows that no pom defines").isEmpty();
    }

    @Test
    void aMisspelledProfileIsFound() {
        Path fixture = RepoRoot.find().resolve(FIXTURE);
        assertThat(unknownProfiles(fixture)).containsExactly("ci.yml: integraton");
    }

    /** "workflow file: profile" for each requested profile that no pom of the build defines. */
    static List<String> unknownProfiles(Path root) {
        Set<String> defined = profilesDefined(root);
        List<String> unknown = new ArrayList<>();
        for (String requested : profilesRequested(root)) {
            String profile = requested.substring(requested.indexOf(": ") + 2);
            if (!defined.contains(profile)) {
                unknown.add(requested);
            }
        }
        return unknown;
    }

    /** "workflow file: profile" for every -P name on a line that runs the Maven wrapper. */
    static Set<String> profilesRequested(Path root) {
        Set<String> requested = new TreeSet<>();
        Path workflows = root.resolve(".github").resolve("workflows");
        try (Stream<Path> files = Files.list(workflows)) {
            for (Path file : files.filter(path -> path.toString().matches(".*\\.ya?ml")).sorted().toList()) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.contains("mvnw")) {
                        continue;
                    }
                    Matcher flag = PROFILE_FLAG.matcher(line);
                    while (flag.find()) {
                        for (String name : flag.group(1).split(",")) {
                            String profile = name.replaceFirst("^[!?]+", "").strip();
                            if (!profile.isEmpty()) {
                                requested.add(file.getFileName() + ": " + profile);
                            }
                        }
                    }
                }
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
        return requested;
    }

    /** Profile ids of the root pom and every module it lists, recursively. */
    static Set<String> profilesDefined(Path root) {
        Set<String> ids = new TreeSet<>();
        collect(root, ids);
        return ids;
    }

    private static void collect(Path dir, Set<String> ids) {
        Path pom = dir.resolve("pom.xml");
        if (!Files.isRegularFile(pom)) {
            return;
        }
        try {
            String xml = Files.readString(pom, StandardCharsets.UTF_8);
            Matcher id = PROFILE_ID.matcher(xml);
            while (id.find()) {
                ids.add(id.group(1));
            }
            Matcher module = MODULE.matcher(xml);
            while (module.find()) {
                collect(dir.resolve(module.group(1)).normalize(), ids);
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
