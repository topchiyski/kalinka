package academy.server.diagnose;

import academy.testkit.TestCase;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** The diagnose command sends nothing: only the port check touches the network, and only 127.0.0.1. */
@AnalyzeClasses(packages = "academy.server.diagnose", importOptions = ImportOption.DoNotIncludeTests.class)
class DiagnoseBoundariesTest {

    static final String PORT_CHECK = "academy.server.diagnose.PortCheck";

    /** No class but the port check uses a network type of the JDK or of Spring. */
    @ArchTest
    @TestCase("SECURITY-28")
    static final ArchRule onlyThePortCheckTouchesTheNetwork =
        noClasses().that().doNotHaveFullyQualifiedName(PORT_CHECK)
            .should().dependOnClassesThat().resideInAnyPackage("java.net..", "javax.net..",
                    "org.springframework.web.client..", "org.springframework.http.client..")
            .because("the bundle stays on this computer until the person sends it");

    /** The port check names no host: its one address is given as four bytes. */
    @ArchTest
    @TestCase("SECURITY-28")
    static final ArchRule thePortCheckNamesNoHost =
        noClasses().that().haveFullyQualifiedName(PORT_CHECK)
            .should().callMethod(InetAddress.class, "getByName", String.class)
            .orShould().callMethod(InetAddress.class, "getAllByName", String.class)
            .orShould().callMethod(InetAddress.class, "getByAddress", String.class, byte[].class)
            .orShould().callConstructor(InetSocketAddress.class, String.class, int.class)
            .orShould().callMethod(InetSocketAddress.class, "createUnresolved", String.class, int.class)
            .orShould().dependOnClassesThat().resideInAnyPackage("java.net.http..")
            .orShould().dependOnClassesThat().haveSimpleNameEndingWith("URLConnection")
            .because("a host name would be looked up, and the check must reach 127.0.0.1 only");
}
