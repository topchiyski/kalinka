package academy.testkit.coderules;

import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePathScanner;

import javax.lang.model.element.Modifier;
import java.util.ArrayList;
import java.util.List;

/** A walk over one file's tree that reports the breaks of one group of Java rules. */
abstract class RuleScanner extends TreePathScanner<Void, Void> {

    private final JavaSource source;
    private final List<Finding> findings = new ArrayList<>();

    RuleScanner(JavaSource source) {
        this.source = source;
    }

    /** Walks the whole file once and returns what the walk found, one finding per place. */
    final List<Finding> findings() {
        scan(source.unit(), null);
        // The parser copies a record's header into its compact constructor, so a component is met twice.
        return findings.stream().distinct().toList();
    }

    final void report(FindingKind kind, Tree tree, String detail) {
        findings.add(source.finding(kind, tree, detail));
    }

    /** True when the declaration being visited carries a Javadoc comment. */
    final boolean hasJavadoc() {
        return source.hasJavadoc(getCurrentPath());
    }

    /** The tree that holds the one being visited. */
    final Tree enclosing() {
        return getCurrentPath().getParentPath().getLeaf();
    }

    static boolean has(ModifiersTree modifiers, Modifier modifier) {
        return modifiers.getFlags().contains(modifier);
    }

    /** True when the modifiers carry an annotation of this simple name, written plain or in full. */
    static boolean annotated(ModifiersTree modifiers, String simpleName) {
        return modifiers.getAnnotations().stream()
                .map(annotation -> annotation.getAnnotationType().toString())
                .anyMatch(type -> type.equals(simpleName) || type.endsWith("." + simpleName));
    }

    /** True for an interface or an annotation type, whose members are static and public by the language. */
    static boolean interfaceLike(Tree tree) {
        return tree.getKind() == Tree.Kind.INTERFACE || tree.getKind() == Tree.Kind.ANNOTATION_TYPE;
    }
}
