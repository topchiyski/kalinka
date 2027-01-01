package academy.testkit.coderules;

import com.sun.source.tree.CatchTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;

/**
 * Finds one-letter names in every variable, method and type parameter a file declares. The unnamed variable _
 * passes only as an unused catch or lambda parameter.
 */
final class NameScanner extends RuleScanner {

    NameScanner(JavaSource source) {
        super(source);
    }

    @Override
    public Void visitVariable(VariableTree variable, Void nothing) {
        String name = variable.getName().toString();
        if (isUnnamed(name) && !isCatchOrLambdaParameter()) {
            report(FindingKind.ONE_LETTER_NAME, variable,
                    "the unnamed variable _ stands only for an unused catch or lambda parameter");
        } else if (name.length() == 1 && !isUnnamed(name)) {
            report(FindingKind.ONE_LETTER_NAME, variable, "variable " + name + ": write a whole word");
        }
        return super.visitVariable(variable, nothing);
    }

    @Override
    public Void visitMethod(MethodTree method, Void nothing) {
        String name = method.getName().toString();
        if (name.length() == 1) {
            report(FindingKind.ONE_LETTER_NAME, method, "method " + name + ": write a whole word");
        }
        return super.visitMethod(method, nothing);
    }

    @Override
    public Void visitTypeParameter(TypeParameterTree typeParameter, Void nothing) {
        String name = typeParameter.getName().toString();
        if (name.length() == 1) {
            report(FindingKind.ONE_LETTER_NAME, typeParameter, "type parameter " + name + ": write a whole word");
        }
        return super.visitTypeParameter(typeParameter, nothing);
    }

    // The parser may give the unnamed variable the name _ or an empty name.
    private static boolean isUnnamed(String name) {
        return name.isEmpty() || name.equals("_");
    }

    private boolean isCatchOrLambdaParameter() {
        return enclosing() instanceof CatchTree || enclosing() instanceof LambdaExpressionTree;
    }
}
