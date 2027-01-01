package academy.core;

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
 * Architecture rules for academy-core (docs/testing/test-architecture.md#architecture-rules).
 * Only production classes are analyzed; test classes and fixtures are left out.
 */
@AnalyzeClasses(packages = "academy.core", importOptions = ImportOption.DoNotIncludeTests.class)
class CoreBoundariesTest {

    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-01")
    static final ArchRule coreHasNoSpring =
        noClasses().should().dependOnClassesThat().resideInAPackage("org.springframework..");

    /** java.nio.file.Files methods that write, create or delete files or folders. */
    static final Set<String> WRITING_FILES_METHODS = Set.of("write", "writeString", "newOutputStream",
            "newBufferedWriter", "newByteChannel", "createFile", "createDirectory", "createDirectories",
            "createTempFile", "createTempDirectory", "createLink", "createSymbolicLink", "copy", "move",
            "delete", "deleteIfExists", "setAttribute", "setLastModifiedTime", "setPosixFilePermissions", "setOwner");

    static final DescribedPredicate<JavaMethodCall> WRITES_FILES = DescribedPredicate.describe(
            "a java.nio.file.Files method that writes, creates or deletes files or folders",
            call -> call.getTargetOwner().isEquivalentTo(Files.class)
                    && WRITING_FILES_METHODS.contains(call.getName()));

    /**
     * Only EventLog writes to the academy home (test-architecture), scoped to this module: no class
     * outside academy.core.log writes files.
     */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-02")
    static final ArchRule onlyTheLogPackageWritesFiles =
        noClasses().that().resideOutsideOfPackage("academy.core.log..")
            .should().dependOnClassesThat().belongToAnyOf(FileChannel.class, FileOutputStream.class, FileWriter.class,
                    RandomAccessFile.class)
            .orShould().callMethodWhere(WRITES_FILES)
            .because("only EventLog writes to the academy home");

    /** Every other module leans on core, so core leans only on the JDK and Jackson. */
    @ArchTest
    @TestCase("TEST-CONDITION-ARCHITECTURE-08")
    static final ArchRule coreDependsOnlyOnTheJdkAndJackson =
        classes().should().onlyDependOnClassesThat()
            .resideInAnyPackage("academy.core..", "java..", "com.fasterxml.jackson..", "tools.jackson..")
            .because("core owns learner data and must not pull a framework in");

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
            CoreBoundariesTest::isAllowedDependency);

    static final DescribedPredicate<JavaAccess<?>> UNLISTED_REFLECTIVE_MEMBER = DescribedPredicate.describe(
            "a reflective member of Class, or a member of MethodHandles.Lookup, that the exception list does not allow",
            CoreBoundariesTest::isUnlistedReflectiveMember);

    /** JUnit's support classes do the reflection the engine needs; any other use is listed with its reason. */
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
                    .flatMap(CoreBoundariesTest::classAndWhat)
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
