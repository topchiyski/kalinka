package academy.testkit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The launcher's self-test runs one lesson test and then waits for that test's item in the event
 * log. Both names are text in {@code tools/launcher/Academy.java}, so a renamed item or test would
 * only show at self-test time. This test reads them and proves the item is in a lesson's
 * front-matter and the test method is in the course's test sources.
 */
class LauncherSelfTestTargetTest {

    static final Path LAUNCHER = Path.of("tools", "launcher", "Academy.java");
    static final Path LESSONS = Path.of("courses", "api-rest-assured", "lessons");
    static final Path TEST_SOURCES = Path.of("courses", "api-rest-assured", "src", "test", "java");
    /** The value Surefire's {@code -Dtest} takes: a simple class name, {@code #}, a method name. */
    static final Pattern CLASS_AND_METHOD = Pattern.compile("([A-Z]\\w*)#(\\w+)");

    final Path root = RepoRoot.find();

    @Test
    void theSelfTestItemIsAnItemOfALesson() {
        String item = launcherConstant("SELF_TEST_ITEM");

        List<String> items = lessonItems();

        assertThat(items)
                .as("item IDs in the front-matter of the lessons in %s; the launcher's SELF_TEST_ITEM names one",
                        LESSONS)
                .contains(item);
    }

    @Test
    void theSelfTestTestIsATestMethodOfTheCourse() {
        String test = launcherConstant("SELF_TEST_TEST");
        Matcher target = CLASS_AND_METHOD.matcher(test);
        assertThat(target.matches()).as("SELF_TEST_TEST \"%s\" has the form Class#method", test).isTrue();

        List<String> methods = testMethodsOf(target.group(1));

        assertThat(methods).as("test methods of %s.java under %s; the launcher's SELF_TEST_TEST names one",
                target.group(1), TEST_SOURCES).contains(target.group(2));
    }

    private String launcherConstant(String name) {
        String source = String.join("\n", DocsChecker.lines(root.resolve(LAUNCHER)));
        Matcher constant = Pattern.compile("static final String " + name + "\\s*=\\s*\"([^\"]*)\";").matcher(source);
        assertThat(constant.find()).as("%s declares the string constant %s", LAUNCHER, name).isTrue();
        return constant.group(1);
    }

    private List<String> lessonItems() {
        try (Stream<Path> files = Files.list(root.resolve(LESSONS))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted()
                    .flatMap(lesson -> FrontMatter.read(lesson).items().stream())
                    .map(FrontMatter.Item::id)
                    .toList();
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot list " + LESSONS, failure);
        }
    }

    private List<String> testMethodsOf(String className) {
        try (Stream<Path> files = Files.walk(root.resolve(TEST_SOURCES))) {
            return files.filter(file -> file.getFileName().toString().equals(className + ".java")).sorted()
                    .flatMap(file -> TestSource.methodsOf(file).stream())
                    .map(TestSource.Method::name)
                    .toList();
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot walk " + TEST_SOURCES, failure);
        }
    }
}
