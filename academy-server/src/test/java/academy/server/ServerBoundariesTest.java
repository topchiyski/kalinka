package academy.server;

import academy.shelf.ShelfApi;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.net.URLConnection;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.tngtech.archunit.lang.conditions.ArchConditions.accessTargetWhere;
import static com.tngtech.archunit.lang.conditions.ArchConditions.never;
import static com.tngtech.archunit.lang.conditions.ArchConditions.onlyHaveDependenciesWhere;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules for academy-server (docs/testing/test-architecture.md#architecture-rules).
 * Only production classes are analyzed; test classes and fixtures are left out.
 */
@AnalyzeClasses(packages = "academy.server", importOptions = ImportOption.DoNotIncludeTests.class)
class ServerBoundariesTest {

    /** java.nio.file.Files methods that write, create or delete files or folders. */
    static final Set<String> WRITING_FILES_METHODS = Set.of("write", "writeString", "newOutputStream",
            "newBufferedWriter", "newByteChannel", "createFile", "createDirectory", "createDirectories",
            "createTempFile", "createTempDirectory", "createLink", "createSymbolicLink", "copy", "move",
            "delete", "deleteIfExists", "setAttribute", "setLastModifiedTime", "setPosixFilePermissions", "setOwner");

    static final DescribedPredicate<JavaMethodCall> WRITES_FILES = DescribedPredicate.describe(
            "a java.nio.file.Files method that writes, creates or deletes files or folders",
            call -> call.getTargetOwner().isEquivalentTo(Files.class)
                    && WRITING_FILES_METHODS.contains(call.getName()));

    /** Controllers answer from snapshots and services; they never touch the file system. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-05")
    static final ArchRule controllersDoNotTouchTheFileSystem =
        noClasses().that().areAnnotatedWith(RestController.class).or().areAnnotatedWith(Controller.class)
            .should().dependOnClassesThat().resideInAnyPackage("java.nio.file..", "java.nio.channels..")
            .orShould().dependOnClassesThat().belongToAnyOf(File.class, FileOutputStream.class, FileWriter.class,
                    RandomAccessFile.class)
            .because("only the ingestor reads the event log, and only the clip fetcher writes files");

    /** The one server class that goes online, and that writes files: videos, into the clip folder. */
    static final String CLIP_FETCHER = "academy.server.clip.ClipFetcher";

    /** The one server class that hands a change of the event log to academy-core's log package. */
    static final String PROGRESS_LOG = "academy.server.progress.ProgressLog";

    /**
     * Only academy-core's log package writes to the academy home, and only ProgressLog asks it for a change. The
     * server writes no file itself, with one exception: the clip fetcher puts checked videos into the clip folder.
     */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-07")
    static final ArchRule serverWritesNoFiles =
        noClasses().that().doNotHaveFullyQualifiedName(CLIP_FETCHER)
            .should().dependOnClassesThat().belongToAnyOf(FileChannel.class, FileOutputStream.class,
                    FileWriter.class, RandomAccessFile.class)
            .orShould().callMethodWhere(WRITES_FILES)
            .because("only academy-core's log package writes to the academy home, and only " + CLIP_FETCHER
                    + " writes to the clip folder");

    /** One class goes online, so what it asks for, and what it sends, is read in one place. */
    @ArchTest
    @TestCase("SECURITY-20")
    static final ArchRule onlyTheClipFetcherGoesOnline =
        noClasses().that().doNotHaveFullyQualifiedName(CLIP_FETCHER)
            .should().dependOnClassesThat().areAssignableTo(URLConnection.class)
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.net.URL")
            .orShould().dependOnClassesThat().resideInAnyPackage("java.net.http..",
                    "org.springframework.web.client..", "org.springframework.http.client..")
            .because("a second way to the internet would skip the fetcher's host list and its checksum");

    /** Appends, resets and undos reach the log package through ProgressLog, so each one is ordered with ingestion. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-07")
    static final ArchRule onlyProgressLogChangesTheLog =
        noClasses().that().doNotHaveFullyQualifiedName(PROGRESS_LOG)
            .should().dependOnClassesThat().haveFullyQualifiedName("academy.core.log.EventLog")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("academy.core.log.LogArchive")
            .because("only " + PROGRESS_LOG + " hands a change of the event log to academy-core's log package");

    /** Progress, ingestion and the stream never branch on a planted bug. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-10")
    static final ArchRule bugsStayInsideTheShelf =
        noClasses().should().dependOnClassesThat().resideInAPackage("academy.shelf.bug..")
            .because("a planted bug changes only the documented behavior of the Shelf");

    /** A class that hands a request to {@code ShelfApi.answer}: an HTTP adapter of the Shelf. */
    static final DescribedPredicate<JavaClass> HANDS_A_REQUEST_TO_THE_SHELF = DescribedPredicate.describe(
            "hand a request to ShelfApi.answer",
            javaClass -> javaClass.getMethodCallsFromSelf().stream().anyMatch(call ->
                    call.getTargetOwner().isEquivalentTo(ShelfApi.class) && call.getName().equals("answer")));

    /** An adapter only translates: every decision about a planted bug belongs to the Shelf's handler. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-16")
    static final ArchRule adaptersOnlyTranslate =
        noClasses().that(HANDS_A_REQUEST_TO_THE_SHELF)
            .should().dependOnClassesThat().resideInAPackage("academy.shelf.bug..")
            .because("an HTTP adapter of the Shelf translates a request in and a response out, and decides nothing");

    /** The one server class that starts a process: an IDE program, with an argument list. */
    static final String LAUNCHER = "academy.server.ide.ProcessLauncher";

    static final DescribedPredicate<JavaAccess<?>> STARTS_A_PROCESS = DescribedPredicate.describe(
            "Runtime.exec, or ProcessBuilder outside " + LAUNCHER, ServerBoundariesTest::startsAProcess);

    /** Only the launcher starts a process, so every launch passes its checks: no shell, a cleaned environment. */
    @ArchTest
    static final ArchRule onlyTheLauncherStartsProcesses =
        noClasses().should().accessTargetWhere(STARTS_A_PROCESS)
            .because("a second way to start a process would skip the launcher's rules");

    /** Helper, Manager, Processor, Util and Impl tell a reader that nobody decided what the class is. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-14")
    static final ArchRule aNameSaysWhatAClassIs =
        noClasses().should().haveNameMatching(".*(Helper|Manager|Processor|Utils?|Impl)(\\$.*)?");

    /** Where the reflection a class may use is listed, one line per class: class | what | why | dated | review. */
    static final Path REFLECTION_EXCEPTIONS =
            RepoRoot.find().resolve("academy-testkit/src/test/resources/code-rules/reflection-exceptions.txt");

    /** The reflective members of java.lang.Class; a method named getMethod on another type is not one. */
    static final Set<String> REFLECTIVE_CLASS_MEMBERS = Set.of("forName", "getMethod", "getMethods",
            "getDeclaredMethod", "getDeclaredMethods", "getField", "getFields", "getDeclaredField", "getDeclaredFields",
            "getConstructor", "getConstructors", "getDeclaredConstructor", "getDeclaredConstructors", "newInstance",
            "getAnnotation", "getAnnotations", "getDeclaredAnnotation", "getDeclaredAnnotations",
            "getAnnotationsByType", "isAnnotationPresent", "getRecordComponents");

    /** Each listed class with one type or member of reflection it may use, as "class what". */
    static final Set<String> ALLOWED_REFLECTION = allowedReflection();

    static final DescribedPredicate<Dependency> NO_UNLISTED_REFLECTION_TYPE = DescribedPredicate.describe(
            "the target is no java.lang.reflect type, or the exception list allows it",
            ServerBoundariesTest::isAllowedDependency);

    static final DescribedPredicate<JavaAccess<?>> UNLISTED_REFLECTIVE_MEMBER = DescribedPredicate.describe(
            "a reflective member of Class, or a member of MethodHandles.Lookup, that the exception list does not allow",
            ServerBoundariesTest::isUnlistedReflectiveMember);

    /** Spring does the reflection the server needs; any reflection in the server's own code is listed. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-17")
    static final ArchRule reflectionIsListed =
        classes().should(onlyHaveDependenciesWhere(NO_UNLISTED_REFLECTION_TYPE))
            .andShould(never(accessTargetWhere(UNLISTED_REFLECTIVE_MEMBER)))
            .because("reflection skips the compiler's checks, so each use is named with its reason and a review date");

    private static boolean startsAProcess(JavaAccess<?> access) {
        boolean exec = access.getTargetOwner().isEquivalentTo(Runtime.class) && access.getName().equals("exec");
        boolean builder = access.getTargetOwner().isEquivalentTo(ProcessBuilder.class)
                && !access.getOriginOwner().getName().equals(LAUNCHER);
        return exec || builder;
    }

    private static boolean isAllowedDependency(Dependency dependency) {
        JavaClass target = dependency.getTargetClass();
        return !target.getPackageName().equals("java.lang.reflect")
                || isListed(dependency.getOriginClass(), target.getName());
    }

    private static boolean isUnlistedReflectiveMember(JavaAccess<?> access) {
        JavaClass owner = access.getTargetOwner();
        boolean reflective = owner.isEquivalentTo(MethodHandles.Lookup.class)
                || owner.isEquivalentTo(Class.class) && REFLECTIVE_CLASS_MEMBERS.contains(access.getName());
        return reflective && !isListed(access.getOriginOwner(), owner.getName() + "." + access.getName());
    }

    // A nested class or a lambda of a listed class uses reflection on that class's behalf.
    private static boolean isListed(JavaClass origin, String what) {
        String topLevel = origin.getName().split("\\$")[0];
        return ALLOWED_REFLECTION.contains(topLevel + " " + what);
    }

    private static Set<String> allowedReflection() {
        try (Stream<String> lines = Files.lines(REFLECTION_EXCEPTIONS)) {
            return lines.filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .flatMap(ServerBoundariesTest::classAndWhat)
                    .collect(Collectors.toUnmodifiableSet());
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read the reflection exception list " + REFLECTION_EXCEPTIONS,
                    unreadable);
        }
    }

    // A line without its reason or its dates would allow reflection nobody has to look at again.
    private static Stream<String> classAndWhat(String line) {
        String[] fields = line.split("\\|");
        if (fields.length != 5 || Arrays.stream(fields).anyMatch(String::isBlank)) {
            throw new IllegalStateException("Each line of " + REFLECTION_EXCEPTIONS
                    + " needs five fields, class | what | why | dated | review, and this one has not: " + line);
        }
        return Arrays.stream(fields[1].split(",")).map(what -> fields[0].strip() + " " + what.strip());
    }
}
