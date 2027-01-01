package academy.core.log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts a test-source main class in a separate JVM: {@code bin/java} under {@code java.home},
 * with this JVM's {@code java.class.path}. Surefire and Failsafe run with
 * {@code useManifestOnlyJar=false} (root pom), so that property holds the full test classpath.
 */
final class ChildJvm {

    private ChildJvm() {
    }

    static Process start(Class<?> main, Path output, String... args) throws IOException {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command = new ArrayList<>(List.of(java, "-cp", System.getProperty("java.class.path"), main.getName()));
        command.addAll(List.of(args));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
    }

    /** Waits until {@code file} exists or the process ends; false on timeout or early exit. */
    static boolean awaitFile(Path file, Process process, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (Files.exists(file)) {
                return true;
            }
            if (!process.isAlive()) {
                return Files.exists(file);
            }
            Thread.sleep(5);
        }
        return false;
    }

    static void destroy(List<Process> processes) {
        for (Process process : processes) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }
}
