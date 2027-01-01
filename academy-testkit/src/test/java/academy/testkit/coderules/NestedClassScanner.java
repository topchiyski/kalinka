package academy.testkit.coderules;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.Tree;

import javax.lang.model.element.Modifier;

/**
 * Finds static nested classes that are not private. Nested records, enums and interfaces are left to their own
 * reasons: a record is data, and Spring binds some of them by name.
 */
final class NestedClassScanner extends RuleScanner {

    NestedClassScanner(JavaSource source) {
        super(source);
    }

    @Override
    public Void visitClass(ClassTree type, Void nothing) {
        if (type.getKind() == Tree.Kind.CLASS && enclosing() instanceof ClassTree outer && isStatic(type, outer)
                && !has(type.getModifiers(), Modifier.PRIVATE)) {
            report(FindingKind.NESTED_CLASS_NOT_PRIVATE, type, "the static nested class " + type.getSimpleName()
                    + " is not private: make it private, or a top-level class when another class reads it");
        }
        return super.visitClass(type, nothing);
    }

    private static boolean isStatic(ClassTree type, ClassTree outer) {
        return has(type.getModifiers(), Modifier.STATIC) || interfaceLike(outer);
    }
}
