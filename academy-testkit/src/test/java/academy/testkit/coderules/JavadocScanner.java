package academy.testkit.coderules;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;

import javax.lang.model.element.Modifier;

/**
 * Finds a public type or public method with no Javadoc, and Javadoc on a private member. A method marked
 * {@code @Override} takes the contract it overrides, and a constructor is not a method.
 */
final class JavadocScanner extends RuleScanner {

    JavadocScanner(JavaSource source) {
        super(source);
    }

    @Override
    public Void visitClass(ClassTree type, Void nothing) {
        Tree enclosing = enclosing();
        if (enclosing instanceof NewClassTree) {
            return super.visitClass(type, nothing);
        }
        boolean memberOfAnInterface = enclosing instanceof ClassTree outer && interfaceLike(outer);
        if ((has(type.getModifiers(), Modifier.PUBLIC) || memberOfAnInterface) && !hasJavadoc()) {
            report(FindingKind.JAVADOC_MISSING, type, "the public type " + type.getSimpleName() + " has no Javadoc");
        }
        reportJavadocOnPrivate(type.getModifiers(), type, "type " + type.getSimpleName());
        return super.visitClass(type, nothing);
    }

    @Override
    public Void visitMethod(MethodTree method, Void nothing) {
        if (!(enclosing() instanceof ClassTree owner) || isAnonymousBody()) {
            return super.visitMethod(method, nothing);
        }
        boolean constructor = method.getName().contentEquals("<init>");
        boolean isPublic = has(method.getModifiers(), Modifier.PUBLIC)
                || (interfaceLike(owner) && !has(method.getModifiers(), Modifier.PRIVATE));
        if (isPublic && !constructor && !annotated(method.getModifiers(), "Override") && !hasJavadoc()) {
            report(FindingKind.JAVADOC_MISSING, method, "the public method " + method.getName() + " has no Javadoc");
        }
        String what = constructor ? "constructor" : "method " + method.getName();
        reportJavadocOnPrivate(method.getModifiers(), method, what);
        return super.visitMethod(method, nothing);
    }

    @Override
    public Void visitVariable(VariableTree variable, Void nothing) {
        if (enclosing() instanceof ClassTree) {
            reportJavadocOnPrivate(variable.getModifiers(), variable, "field " + variable.getName());
        }
        return super.visitVariable(variable, nothing);
    }

    private void reportJavadocOnPrivate(ModifiersTree modifiers, Tree declaration, String what) {
        if (has(modifiers, Modifier.PRIVATE) && hasJavadoc()) {
            report(FindingKind.JAVADOC_ON_PRIVATE, declaration, "the private " + what
                    + " has Javadoc: use a line comment for a why, or none");
        }
    }

    private boolean isAnonymousBody() {
        return getCurrentPath().getParentPath().getParentPath().getLeaf() instanceof NewClassTree;
    }
}
