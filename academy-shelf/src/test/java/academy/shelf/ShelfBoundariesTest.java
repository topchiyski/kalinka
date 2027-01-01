package academy.shelf;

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

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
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
 * Architecture rules for academy-shelf (docs/testing/test-architecture.md#architecture-rules).
 * Only production classes are analyzed; test classes and fixtures are left out.
 */
@AnalyzeClasses(packages = "academy.shelf", importOptions = ImportOption.DoNotIncludeTests.class)
class ShelfBoundariesTest {

    /** java.nio.file.Files methods that write, create or delete files or folders. */
    static final Set<String> WRITING_FILES_METHODS = Set.of("write", "writeString", "newOutputStream",
            "newBufferedWriter", "newByteChannel", "createFile", "createDirectory", "createDirectories",
            "createTempFile", "createTempDirectory", "createLink", "createSymbolicLink", "copy", "move",
            "delete", "deleteIfExists", "setAttribute", "setLastModifiedTime", "setPosixFilePermissions", "setOwner");

    static final DescribedPredicate<JavaMethodCall> WRITES_FILES = DescribedPredicate.describe(
            "a java.nio.file.Files method that writes, creates or deletes files or folders",
            call -> call.getTargetOwner().isEquivalentTo(Files.class)
                    && WRITING_FILES_METHODS.contains(call.getName()));

    /** The Shelf answers from memory: no class of it reads or writes the file system. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-05")
    static final ArchRule theShelfDoesNotTouchTheFileSystem =
        noClasses().should().dependOnClassesThat().resideInAnyPackage("java.nio.file..", "java.nio.channels..")
            .orShould().dependOnClassesThat().belongToAnyOf(File.class, FileOutputStream.class, FileWriter.class,
                    RandomAccessFile.class)
            .because("the Shelf keeps its books and tokens in memory");

    /**
     * The grading engine starts the Shelf alone, in-process: it must need no other academy module,
     * neither the server nor academy-core nor the engine itself, and no web framework or servlet
     * container, so a learner's test JVM carries only the JDK and Jackson for it.
     */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-06")
    static final ArchRule theShelfNeedsNoOtherModuleAndNoFramework =
        noClasses().should().dependOnClassesThat().resideInAnyPackage("academy.server..", "academy.core..",
                "academy.junit..", "org.springframework..", "jakarta..", "org.apache..")
            .because("a test JVM loads the Shelf without the server, the event log, the grading engine or Spring");

    /** Only academy-core's EventLog writes to the academy home; the Shelf writes no files at all. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-07")
    static final ArchRule shelfWritesNoFiles =
        noClasses().should().dependOnClassesThat().belongToAnyOf(FileChannel.class, FileOutputStream.class,
                    FileWriter.class, RandomAccessFile.class)
            .orShould().callMethodWhere(WRITES_FILES)
            .because("only EventLog writes to the academy home, and the Shelf keeps its data in memory");

    /** A class that hands a request to {@code ShelfApi.answer}: an HTTP adapter of the Shelf. */
    static final DescribedPredicate<JavaClass> HANDS_A_REQUEST_TO_THE_SHELF = DescribedPredicate.describe(
            "hand a request to ShelfApi.answer",
            javaClass -> javaClass.getMethodCallsFromSelf().stream().anyMatch(call ->
                    call.getTargetOwner().isEquivalentTo(ShelfApi.class) && call.getName().equals("answer")));

    /** The in-process adapter only translates, as the server's does: planted bugs are the handler's. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-16")
    static final ArchRule adaptersOnlyTranslate =
        noClasses().that(HANDS_A_REQUEST_TO_THE_SHELF)
            .should().dependOnClassesThat().resideInAPackage("academy.shelf.bug..")
            .because("an HTTP adapter of the Shelf translates a request in and a response out, and decides nothing");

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
            ShelfBoundariesTest::isAllowedDependency);

    static final DescribedPredicate<JavaAccess<?>> UNLISTED_REFLECTIVE_MEMBER = DescribedPredicate.describe(
            "a reflective member of Class, or a member of MethodHandles.Lookup, that the exception list does not allow",
            ShelfBoundariesTest::isUnlistedReflectiveMember);

    /** The Shelf answers from plain code; any reflection in it is listed with its reason. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-17")
    static final ArchRule reflectionIsListed =
        classes().should(onlyHaveDependenciesWhere(NO_UNLISTED_REFLECTION_TYPE))
            .andShould(never(accessTargetWhere(UNLISTED_REFLECTIVE_MEMBER)))
            .because("reflection skips the compiler's checks, so each use is named with its reason and a review date");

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
                    .flatMap(ShelfBoundariesTest::classAndWhat)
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
