package academy.server.ide;

import academy.server.catalog.LessonCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The IDE beans on the real computer: its process list, its environment and its install places. */
@Configuration(proxyBeanMethods = false)
class IdeConfig {

    private static final Logger LOG = LoggerFactory.getLogger(IdeConfig.class);

    @Bean
    Launcher launcher(IdeSettings settings) {
        return new ProcessLauncher(System.getenv(), OperatingSystem.current(), settings.launchWait());
    }

    @Bean
    IdeFinder ideFinder(IdeSettings settings) {
        OperatingSystem system = OperatingSystem.current();
        InstallRoots roots = InstallRoots.read(rootNames(system), System::getenv);
        if (!settings.tryUnclickedPrograms()) {
            return new IdeFinder(IdeTable.ENTRIES, system, IdeConfig::runningPrograms, roots);
        }
        LOG.info("open in IDE: the server also tries the IDE programs no real click has proved yet, as {} asks",
                "academy.ide.try-unclicked-programs");
        return IdeFinder.withUnclickedPrograms(IdeTable.ENTRIES, system, IdeConfig::runningPrograms, roots);
    }

    @Bean
    CourseFolder courseFolder(Environment environment, LessonCatalog catalog) {
        return new CourseFolder(CourseFolder.start(environment), catalog);
    }

    @Bean
    IdeOpener ideOpener(CourseFolder courseFolder, IdeFinder finder, Launcher launcher) {
        return new IdeOpener(courseFolder, finder, launcher, Path.of(System.getProperty("user.home", "")), LOG::info);
    }

    private static Set<String> rootNames(OperatingSystem system) {
        return IdeTable.ENTRIES.stream().filter(entry -> entry.system() == system)
                .flatMap(entry -> entry.places().stream()).map(InstallPlace::root).collect(Collectors.toSet());
    }

    private static List<RunningProgram> runningPrograms() {
        return ProcessHandle.allProcesses()
                .map(ProcessHandle::info)
                .flatMap(running -> running.command().flatMap(IdeConfig::programPath)
                        .flatMap(program -> running.startInstant().map(started -> new RunningProgram(program, started)))
                        .stream())
                .toList();
    }

    private static Optional<Path> programPath(String command) {
        try {
            return Optional.of(Path.of(command));
        } catch (InvalidPathException invalid) {
            // A process whose program is no path this system can read is no IDE this server can start.
            return Optional.empty();
        }
    }
}
