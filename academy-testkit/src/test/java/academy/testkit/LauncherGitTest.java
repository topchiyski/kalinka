package academy.testkit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The launcher, {@code tools/launcher/Academy.java}, runs git by an absolute path found on PATH, never
 * by the bare name. The launcher is a single-file program outside the Maven modules, so this test
 * compiles it (with {@code --release 21}, the oldest JDK whose learners must still get the JDK
 * message) and calls its resolver.
 */
class LauncherGitTest {

    @TempDir
    static Path classes;

    private static Method findOnPath;
    private static Method windows;

    @BeforeAll
    static void compileTheLauncher() throws Exception {
        Path source = RepoRoot.find().resolve("tools").resolve("launcher").resolve("Academy.java");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int exit = compiler.run(null, null, errors, "--release", "21", "-d", classes.toString(), source.toString());
        assertThat(exit).as("javac %s: %s", source, errors).isZero();

        URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()},
                LauncherGitTest.class.getClassLoader());
        Class<?> academy = Class.forName("Academy", false, loader);
        findOnPath = academy.getDeclaredMethod("findOnPath", String.class, String.class, boolean.class);
        findOnPath.setAccessible(true);
        windows = academy.getDeclaredMethod("windows");
        windows.setAccessible(true);
    }

    @Test
    void gitIsFoundOnPathAsAnAbsolutePath(@TempDir Path bin) throws Exception {
        Path fake = IsolationGuardTest.fakeExecutable(bin, "git");
        String path = String.join(File.pathSeparator, "", bin.resolve("missing").toString(), bin.toString());

        Optional<?> found = (Optional<?>) findOnPath.invoke(null, "git", path, windows.invoke(null));

        assertThat(found).as("git on PATH %s", path).isPresent();
        assertThat((Path) found.get()).isAbsolute().isEqualTo(fake.toAbsolutePath().normalize());
    }

    @Test
    void aRelativePathEntryStillGivesAnAbsolutePath() throws Exception {
        Path relative = Path.of("target", "launcher-find-on-path-relative");
        IsolationGuardTest.fakeExecutable(relative, "git");

        Optional<?> found = (Optional<?>) findOnPath.invoke(null, "git", relative.toString(), windows.invoke(null));

        assertThat(found).isPresent();
        assertThat((Path) found.get()).isAbsolute();
    }

    @Test
    void noGitOnPathIsEmpty(@TempDir Path bin) throws Exception {
        assertThat((Optional<?>) findOnPath.invoke(null, "git", bin.toString(), windows.invoke(null))).isEmpty();
        assertThat((Optional<?>) findOnPath.invoke(null, "git", "", windows.invoke(null))).isEmpty();
    }
}
