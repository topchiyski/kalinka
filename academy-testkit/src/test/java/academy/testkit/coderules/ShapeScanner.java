package academy.testkit.coderules;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;

import javax.lang.model.element.Modifier;
import java.util.List;

/**
 * Finds the class shapes the Java rules forbid: anonymous classes, inner classes that are not @Nested, local
 * classes, and classes of static members that are not final with one private constructor.
 */
final class ShapeScanner extends RuleScanner {

    ShapeScanner(JavaSource source) {
        super(source);
    }

    @Override
    public Void visitNewClass(NewClassTree creation, Void nothing) {
        if (creation.getClassBody() != null && !isEnumConstantBody(creation)) {
            report(FindingKind.ANONYMOUS_CLASS, creation, "an anonymous class of " + creation.getIdentifier()
                    + ": write a lambda, a method reference or a named private class");
        }
        return super.visitNewClass(creation, nothing);
    }

    @Override
    public Void visitClass(ClassTree type, Void nothing) {
        Tree enclosing = enclosing();
        if (type.getKind() != Tree.Kind.CLASS || enclosing instanceof NewClassTree) {
            return super.visitClass(type, nothing);
        }
        if (enclosing instanceof ClassTree outer && isInner(type, outer)) {
            report(FindingKind.INNER_CLASS, type, "the inner class " + type.getSimpleName()
                    + " is not static: make it a private static class, or mark a test group @Nested");
        } else if (!(enclosing instanceof ClassTree) && !(enclosing instanceof CompilationUnitTree)) {
            report(FindingKind.LOCAL_CLASS, type, "the class " + type.getSimpleName()
                    + " is declared inside a method: make it a private static class");
        }
        if (hasOnlyStaticMembers(type) && !hasTheStaticMembersShape(type)) {
            report(FindingKind.HELPER_CLASS, type, type.getSimpleName()
                    + " has only static members: make it final, with one private constructor that takes nothing");
        }
        return super.visitClass(type, nothing);
    }

    // An enum constant's body is named by its constant, so it is not an anonymous class to a reader.
    private boolean isEnumConstantBody(NewClassTree creation) {
        if (!(enclosing() instanceof VariableTree constant) || constant.getInitializer() != creation) {
            return false;
        }
        Tree holder = getCurrentPath().getParentPath().getParentPath().getLeaf();
        return holder.getKind() == Tree.Kind.ENUM;
    }

    private static boolean isInner(ClassTree type, ClassTree outer) {
        return !has(type.getModifiers(), Modifier.STATIC) && !interfaceLike(outer)
                && !annotated(type.getModifiers(), "Nested");
    }

    // A class with a class-level annotation is configured by a framework, and a class that extends another
    // inherits instance members: neither is a class of static members.
    private static boolean hasOnlyStaticMembers(ClassTree type) {
        if (!type.getModifiers().getAnnotations().isEmpty() || type.getExtendsClause() != null) {
            return false;
        }
        List<Tree> members = type.getMembers().stream()
                .filter(member -> isMember(member) && !isConstructor(member))
                .map(Tree.class::cast)
                .toList();
        return !members.isEmpty() && members.stream().allMatch(ShapeScanner::isStatic);
    }

    private static boolean hasTheStaticMembersShape(ClassTree type) {
        List<MethodTree> constructors = type.getMembers().stream()
                .filter(ShapeScanner::isConstructor)
                .map(MethodTree.class::cast)
                .toList();
        return has(type.getModifiers(), Modifier.FINAL) && constructors.size() == 1
                && isClosedConstructor(constructors.getFirst());
    }

    private static boolean isClosedConstructor(MethodTree constructor) {
        List<? extends Tree> statements = constructor.getBody().getStatements();
        boolean emptyOrThrows = statements.isEmpty()
                || (statements.size() == 1 && statements.getFirst() instanceof ThrowTree);
        return has(constructor.getModifiers(), Modifier.PRIVATE) && constructor.getParameters().isEmpty()
                && emptyOrThrows;
    }

    private static boolean isMember(Tree member) {
        return member instanceof VariableTree || member instanceof MethodTree || member instanceof ClassTree
                || member instanceof BlockTree;
    }

    private static boolean isConstructor(Tree member) {
        return member instanceof MethodTree method && method.getName().contentEquals("<init>");
    }

    private static boolean isStatic(Tree member) {
        return switch (member) {
            case VariableTree field -> has(field.getModifiers(), Modifier.STATIC);
            case MethodTree method -> has(method.getModifiers(), Modifier.STATIC);
            case ClassTree nested -> nested.getKind() != Tree.Kind.CLASS || has(nested.getModifiers(), Modifier.STATIC);
            case BlockTree block -> block.isStatic();
            default -> throw new IllegalArgumentException("not a member: " + member.getKind());
        };
    }
}
