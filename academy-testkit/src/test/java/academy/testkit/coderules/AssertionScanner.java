package academy.testkit.coderules;

import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;

import java.util.List;

/** Finds JUnit's assertions and Hamcrest in a core test, by import or by a call that names the type in full. */
final class AssertionScanner extends RuleScanner {

    private static final List<String> ASSERTION_TYPES = List.of("org.junit.jupiter.api.Assertions",
            "org.junit.jupiter.api.AssertionsKt", "org.junit.Assert", "junit.framework.Assert");
    private static final String HAMCREST = "org.hamcrest.";

    AssertionScanner(JavaSource source) {
        super(source);
    }

    @Override
    public Void visitImport(ImportTree importDeclaration, Void nothing) {
        String imported = importDeclaration.getQualifiedIdentifier().toString();
        boolean assertionType = ASSERTION_TYPES.stream()
                .anyMatch(type -> imported.equals(type) || imported.startsWith(type + "."));
        if (assertionType || imported.startsWith(HAMCREST)) {
            report(FindingKind.ASSERTION_LIBRARY, importDeclaration, "imports " + imported + ": assert with AssertJ");
        }
        // Void has no value but null; returning without super leaves the imported name unwalked, so it is not a call.
        return null;
    }

    @Override
    public Void visitMemberSelect(MemberSelectTree select, Void nothing) {
        String receiver = select.getExpression().toString();
        if (ASSERTION_TYPES.contains(receiver) || isHamcrestType(receiver)) {
            report(FindingKind.ASSERTION_LIBRARY, select, "calls " + select + ": assert with AssertJ");
        }
        return super.visitMemberSelect(select, nothing);
    }

    // A type, not a package: org.hamcrest.Matchers is one, org.hamcrest.core is not.
    private static boolean isHamcrestType(String name) {
        String lastPart = name.substring(name.lastIndexOf('.') + 1);
        return name.startsWith(HAMCREST) && !lastPart.isEmpty() && Character.isUpperCase(lastPart.charAt(0));
    }
}
