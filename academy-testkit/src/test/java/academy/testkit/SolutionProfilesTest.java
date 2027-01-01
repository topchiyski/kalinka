package academy.testkit;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The reference solutions in the course's {@code src/solutions/java} compile and run only in the
 * {@code solutions} and {@code content} profiles (FUNCTIONAL-REQUIREMENT-17), so they never sit next
 * to the learner's exercises, and a solution run writes under {@code target/}, never to the learner's
 * profile. The content checks in {@code src/content/java} compile and run only in the {@code content}
 * profile, which runs them alone. Maven builds what the poms say, so these checks read the poms.
 */
class SolutionProfilesTest {

    static final Path ROOT_POM = Path.of("pom.xml");
    static final Path COURSE_POM = Path.of("courses", "api-rest-assured", "pom.xml");
    static final String SOLUTION_SOURCES = "src/solutions/java";
    static final String CONTENT_SOURCES = "src/content/java";
    static final String CONTENT_PROFILE = "/project/profiles/profile[id='content']";
    static final String BUILD_HELPER = "plugin[artifactId='build-helper-maven-plugin']";
    static final String SUREFIRE = "plugin[artifactId='maven-surefire-plugin']";

    @Test
    void theRootPomManagesBuildHelperAtTheRigsVersion() throws Exception {
        Document root = parse(ROOT_POM);

        String version = text(root, "/project/build/pluginManagement/plugins/" + BUILD_HELPER + "/version");

        assertThat(version).as("build-helper-maven-plugin version in the root pom's pluginManagement")
                .isEqualTo("3.6.2");
    }

    @Test
    void theCoursesMainBuildAddsNoSolutionSources() throws Exception {
        Document course = parse(COURSE_POM);

        List<String> sources = texts(course, "/project/build//source");

        assertThat(sources).as("sources the course pom adds outside its profiles")
                .noneMatch(source -> source.contains("src/solutions"));
    }

    @Test
    void onlyTheSolutionsAndContentProfilesAddTheSolutionSources() throws Exception {
        Document course = parse(COURSE_POM);

        List<String> profiles = texts(course, "/project/profiles/profile[build/plugins/" + BUILD_HELPER
                + "//source='" + SOLUTION_SOURCES + "']/id");

        assertThat(profiles).as("course profiles that add %s", SOLUTION_SOURCES)
                .containsExactlyInAnyOrder("solutions", "content");
    }

    @Test
    void bothProfilesKeepTheRootsAcademyHomeUnderTarget() throws Exception {
        String safetyNet = text(parse(ROOT_POM), "/project/build/pluginManagement/plugins/" + SUREFIRE
                + "/configuration/systemPropertyVariables/academy.home");
        Document course = parse(COURSE_POM);

        List<String> homes = List.of(academyHome(course, "solutions"), academyHome(course, "content"));

        assertThat(safetyNet).as("the root pom's academy.home for tests").startsWith("${project.build.directory}/");
        assertThat(homes).as("academy.home in the course's solutions and content profiles")
                .containsOnly(safetyNet);
    }

    @Test
    void theSolutionsProfileRunsOnlyLessonOneSolutions() throws Exception {
        Document course = parse(COURSE_POM);
        String solutions = "/project/profiles/profile[id='solutions']";

        String skip = text(course, solutions + "/properties/academy.course.tests.skip");
        List<String> includes = texts(course, solutions + "/build/plugins/" + SUREFIRE
                + "/configuration/includes/include");

        assertThat(skip).as("academy.course.tests.skip in the solutions profile").isEqualTo("false");
        assertThat(includes).as("tests the solutions profile runs")
                .containsExactly("academy/restassured/lesson01/*SolutionTest.java");
    }

    @Test
    void theCoursesMainBuildAddsNoContentSources() throws Exception {
        Document course = parse(COURSE_POM);

        List<String> sources = texts(course, "/project/build//source");

        assertThat(sources).as("sources the course pom adds outside its profiles")
                .noneMatch(source -> source.contains("src/content"));
    }

    @Test
    void onlyTheContentProfileAddsTheContentChecks() throws Exception {
        Document course = parse(COURSE_POM);

        List<String> profiles = texts(course, "/project/profiles/profile[build/plugins/" + BUILD_HELPER
                + "//source='" + CONTENT_SOURCES + "']/id");

        assertThat(profiles).as("course profiles that add %s", CONTENT_SOURCES).containsExactly("content");
    }

    @Test
    void theContentProfileRunsTheCourseTests() throws Exception {
        Document course = parse(COURSE_POM);

        String skip = text(course, CONTENT_PROFILE + "/properties/academy.course.tests.skip");

        assertThat(skip).as("academy.course.tests.skip in the content profile").isEqualTo("false");
    }

    @Test
    void theContentProfileRunsOnlyTheContentChecks() throws Exception {
        Document course = parse(COURSE_POM);

        List<String> includes = texts(course, CONTENT_PROFILE + "/build/plugins/" + SUREFIRE
                + "/configuration/includes/include");

        assertThat(includes).as("tests the content profile runs")
                .containsExactly("academy/restassured/content/*Test.java", "academy/restassured/content/*IT.java");
    }

    private static String academyHome(Document course, String profile) throws Exception {
        return text(course, "/project/profiles/profile[id='" + profile + "']/build/plugins/" + SUREFIRE
                + "/configuration/systemPropertyVariables/academy.home");
    }

    private static Document parse(Path pom) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(RepoRoot.find().resolve(pom).toFile());
    }

    private static String text(Document pom, String path) throws Exception {
        return XPathFactory.newInstance().newXPath().evaluate(path, pom).strip();
    }

    private static List<String> texts(Document pom, String path) throws Exception {
        XPath xpath = XPathFactory.newInstance().newXPath();
        NodeList nodes = (NodeList) xpath.evaluate(path, pom, XPathConstants.NODESET);
        List<String> texts = new ArrayList<>();
        for (int index = 0; index < nodes.getLength(); index++) {
            texts.add(nodes.item(index).getTextContent().strip());
        }
        return List.copyOf(texts);
    }
}
