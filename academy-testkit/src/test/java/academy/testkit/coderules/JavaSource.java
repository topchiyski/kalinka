package academy.testkit.coderules;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.TreePath;

/** One parsed Java file: its path from the repository root, its tree, and the positions and Javadoc of its trees. */
record JavaSource(String path, CompilationUnitTree unit, DocTrees trees) {

    /** A finding of this kind at the line where the tree starts. */
    Finding finding(FindingKind kind, Tree tree, String detail) {
        long position = trees.getSourcePositions().getStartPosition(unit, tree);
        return new Finding(path, unit.getLineMap().getLineNumber(position), kind, detail);
    }

    /** True when the declaration at the end of the path carries a Javadoc comment. */
    boolean hasJavadoc(TreePath declaration) {
        return trees.getDocCommentTree(declaration) != null;
    }
}
