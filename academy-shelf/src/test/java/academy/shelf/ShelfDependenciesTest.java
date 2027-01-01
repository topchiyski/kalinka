package academy.shelf;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * academy-shelf depends neither on academy-server nor on a web framework or servlet container, so
 * a test JVM can load the Shelf with the JDK and Jackson alone. Maven also refuses the server
 * dependency as a reactor cycle, but only while the server depends on the Shelf; these checks read
 * the module's own pom and hold on their own.
 */
class ShelfDependenciesTest {

    static final Path POM = Path.of("academy-shelf", "pom.xml");
    /** A copy of the module pom with a dependency on academy-server added. */
    static final String POM_WITH_SERVER = "/shelf-pom-with-server.xml";
    /** A copy of the module pom with a dependency on Spring Web MVC added. */
    static final String POM_WITH_SPRING = "/shelf-pom-with-spring.xml";
    /** groupId prefixes of web frameworks and servlet containers. */
    static final List<String> FRAMEWORK_GROUPS = List.of("org.springframework", "jakarta.", "org.apache.tomcat",
            "org.eclipse.jetty", "io.undertow");

    @Test
    @TestCase("TEST-CONDITION-ARCHITECTURE-15")
    void theShelfDoesNotDependOnTheServer() throws Exception {
        assertNoServerDependency(RepoRoot.find().resolve(POM));
    }

    @Test
    void theCheckFailsOnAPomThatDependsOnTheServer() throws Exception {
        Path pom = Path.of(ShelfDependenciesTest.class.getResource(POM_WITH_SERVER).toURI());

        assertThatThrownBy(() -> assertNoServerDependency(pom))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("academy:academy-server");
    }

    @Test
    @TestCase("TEST-CONDITION-ARCHITECTURE-15")
    void theShelfDependsOnNoWebFrameworkOrContainer() throws Exception {
        assertNoFrameworkDependency(RepoRoot.find().resolve(POM));
    }

    @Test
    void theFrameworkCheckFailsOnAPomThatDependsOnSpring() throws Exception {
        Path pom = Path.of(ShelfDependenciesTest.class.getResource(POM_WITH_SPRING).toURI());

        assertThatThrownBy(() -> assertNoFrameworkDependency(pom))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("org.springframework.boot:spring-boot-starter-webmvc");
    }

    static void assertNoFrameworkDependency(Path pom) throws Exception {
        List<String> dependencies = dependencies(pom);

        assertThat(dependencies).as("dependencies read from %s", pom).isNotEmpty();
        assertThat(dependencies)
                .as("academy-shelf must carry no web framework or servlet container into a test JVM; %s declares", pom)
                .noneMatch(dependency -> FRAMEWORK_GROUPS.stream().anyMatch(dependency::startsWith));
    }

    static void assertNoServerDependency(Path pom) throws Exception {
        List<String> dependencies = dependencies(pom);

        assertThat(dependencies).as("dependencies read from %s", pom).isNotEmpty();
        assertThat(dependencies).as("academy-shelf must not depend on academy-server; %s declares", pom)
                .doesNotContain("academy:academy-server");
    }

    /** groupId:artifactId of every dependency the pom declares, in any section (a profile included). */
    static List<String> dependencies(Path pom) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document document = factory.newDocumentBuilder().parse(pom.toFile());
        XPath xpath = XPathFactory.newInstance().newXPath();
        NodeList nodes = (NodeList) xpath.evaluate("//dependency", document, XPathConstants.NODESET);
        List<String> dependencies = new ArrayList<>();
        for (int index = 0; index < nodes.getLength(); index++) {
            Node dependency = nodes.item(index);
            dependencies.add(xpath.evaluate("groupId", dependency) + ":" + xpath.evaluate("artifactId", dependency));
        }
        return dependencies;
    }
}
