package academy.testkit.coderules;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;

import java.util.Set;

/**
 * Finds prints to the console in product code: a use of System.out or System.err, and printStackTrace() with no
 * argument, which prints to System.err. A class that the list of console writers names for its file may print.
 */
final class ConsolePrintScanner extends RuleScanner {

    private static final Set<String> SYSTEM = Set.of("System", "java.lang.System");
    private static final Set<String> STREAMS = Set.of("out", "err");
    private static final Set<String> STATIC_IMPORTS = Set.of("java.lang.System.out", "java.lang.System.err");

    private final String path;
    private final ConsoleWriters writers;

    ConsolePrintScanner(JavaSource source, ConsoleWriters writers) {
        super(source);
        this.path = source.path();
        this.writers = writers;
    }

    @Override
    public Void visitImport(ImportTree importDeclaration, Void nothing) {
        String imported = importDeclaration.getQualifiedIdentifier().toString();
        if (importDeclaration.isStatic() && STATIC_IMPORTS.contains(imported)) {
            report(FindingKind.CONSOLE_PRINT, importDeclaration, "imports " + imported
                    + ": show a learner line through LearnerConsole, or log it");
        }
        // Void has no value but null; the imported name holds no print of its own.
        return null;
    }

    @Override
    public Void visitMemberSelect(MemberSelectTree select, Void nothing) {
        if (STREAMS.contains(select.getIdentifier().toString()) && SYSTEM.contains(select.getExpression().toString())
                && !insideAWriter()) {
            report(FindingKind.CONSOLE_PRINT, select, "uses " + select
                    + ": show a learner line through LearnerConsole, or log it");
        }
        return super.visitMemberSelect(select, nothing);
    }

    @Override
    public Void visitMethodInvocation(MethodInvocationTree invocation, Void nothing) {
        // With System.out or System.err as its argument, the stream itself is the finding.
        if (invocation.getArguments().isEmpty() && calledName(invocation).equals("printStackTrace")
                && !insideAWriter()) {
            report(FindingKind.CONSOLE_PRINT, invocation,
                    "calls printStackTrace(), which prints to System.err: log the exception, or let it fail loudly");
        }
        return super.visitMethodInvocation(invocation, nothing);
    }

    private static String calledName(MethodInvocationTree invocation) {
        Tree called = invocation.getMethodSelect();
        return switch (called) {
            case MemberSelectTree select -> select.getIdentifier().toString();
            case IdentifierTree name -> name.getName().toString();
            default -> "";
        };
    }

    private boolean insideAWriter() {
        for (TreePath step = getCurrentPath(); step != null; step = step.getParentPath()) {
            if (step.getLeaf() instanceof ClassTree type && writers.allows(path, type.getSimpleName().toString())) {
                return true;
            }
        }
        return false;
    }
}
