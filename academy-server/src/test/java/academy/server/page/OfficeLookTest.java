package academy.server.page;

import academy.testkit.RepoRoot;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules of the one stylesheet that a browser does not show: its colors are the office look's and no others, the
 * look is light only, and nothing comes from the network. The browser tests check the look itself, contrast included.
 */
class OfficeLookTest {

    private static final Path STYLESHEET =
            RepoRoot.find().resolve("academy-server/src/main/resources/static/kalinka.css");
    // The office look's colors, then the three of the development profile's warning.
    private static final Set<String> COLORS = Set.of("#1d2433", "#3d4555", "#5e6676", "#1d4ed8", "#1e40af", "#f7f8fa",
            "#ffffff", "#e4e7eb", "#eef0f3", "#f4f5f7", "#eef1f5", "#f1f3f6", "#a8122a",
            "#fff8c5", "#3b2300", "#d4a72c");
    private static final Pattern COMMENT = Pattern.compile("(?s)/\\*.*?\\*/");
    // The name and the value of one declaration, wherever it stands in a rule, with or without its last semicolon.
    private static final Pattern DECLARATION =
            Pattern.compile("(?m)(?<=[;{}]|^)\\s*(-{0,2}[a-z][a-z-]*)\\s*:\\s*([^;{}]+)(?=[;}])");
    private static final Pattern TAKES_A_COLOR = Pattern.compile("--.*|(?:.*-)?color|background(?:-image)?"
            + "|border(?:-(?:top|right|bottom|left))?|outline|(?:box|text)-shadow|text-decoration|fill|stroke");
    private static final Pattern HEX_COLOR = Pattern.compile("#[0-9a-fA-F]+");
    // What may stand beside a color, or in its place: a named color of the stylesheet's own, a length, a line's kind.
    private static final Pattern NO_COLOR_OF_ITS_OWN = Pattern.compile("var\\(--[a-z-]+\\)|[0-9.]+(?:px|em)?"
            + "|solid|none|underline|transparent|inherit|currentColor");

    /** Every color is one of the office look's, written as a hex value. */
    @Test
    void everyColorIsOneOfTheOfficeLook() {
        List<String> declarations = declarationsThatTakeAColor();
        List<String> foreign = new ArrayList<>();
        for (String declaration : declarations) {
            for (String word : declaration.substring(declaration.indexOf(':') + 1).strip().split("\\s+")) {
                boolean ownColor = HEX_COLOR.matcher(word).matches() && COLORS.contains(word.toLowerCase(Locale.ROOT));
                if (!ownColor && !NO_COLOR_OF_ITS_OWN.matcher(word).matches()) {
                    foreign.add(declaration);
                }
            }
        }

        assertThat(declarations).as("control: the declarations that take a color were found")
                .contains("color: var(--text)", "--text: #1d2433");
        assertThat(foreign).as("a color that is not the office look's, or one written as a name or a function")
                .isEmpty();
    }

    /** The look is light only: a system set to dark gets the same page. */
    @Test
    void theLookIsLightOnly() {
        String rules = rules();

        assertThat(rules).as("the page tells the browser it is light").containsPattern("color-scheme:\\s*light;");
        assertThat(rules).as("no second set of colors for a dark system").doesNotContain("prefers-color-scheme")
                .doesNotContainPattern("color-scheme:[^;]*dark");
    }

    /** The stylesheet loads nothing: no font, no image and no other stylesheet. */
    @Test
    void theStylesheetLoadsNothing() {
        assertThat(rules()).as("a rule that makes the browser load a file").doesNotContain("url(")
                .doesNotContain("@import").doesNotContain("@font-face").doesNotContain("image-set(");
    }

    private static List<String> declarationsThatTakeAColor() {
        List<String> declarations = new ArrayList<>();
        Matcher declaration = DECLARATION.matcher(rules());
        while (declaration.find()) {
            if (TAKES_A_COLOR.matcher(declaration.group(1)).matches()) {
                declarations.add(declaration.group(1) + ": " + declaration.group(2).strip());
            }
        }
        return declarations;
    }

    private static String rules() {
        try {
            return COMMENT.matcher(Files.readString(STYLESHEET, StandardCharsets.UTF_8)).replaceAll("");
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + STYLESHEET, failure);
        }
    }
}
