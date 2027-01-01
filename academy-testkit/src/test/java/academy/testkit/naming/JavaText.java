package academy.testkit.naming;

import java.util.ArrayList;
import java.util.List;

/**
 * A Java source split line by line into its code, its comments (Javadoc included) and its string
 * and character literals. Each list has one entry per source line; a part a line does not have is
 * empty there.
 */
record JavaText(List<String> code, List<String> comments, List<String> literals) {

    static JavaText of(List<String> lines) {
        Splitter splitter = new Splitter();
        lines.forEach(splitter::read);
        return new JavaText(List.copyOf(splitter.code), List.copyOf(splitter.comments),
                List.copyOf(splitter.literals));
    }

    private enum State { CODE, LINE_COMMENT, BLOCK_COMMENT, STRING, TEXT_BLOCK, CHARACTER }

    private static final class Splitter {

        private final List<String> code = new ArrayList<>();
        private final List<String> comments = new ArrayList<>();
        private final List<String> literals = new ArrayList<>();
        private State state = State.CODE;
        private StringBuilder lineCode;
        private StringBuilder lineComment;
        private StringBuilder lineLiteral;

        void read(String line) {
            lineCode = new StringBuilder();
            lineComment = new StringBuilder();
            lineLiteral = new StringBuilder();
            int at = 0;
            while (at < line.length()) {
                at = step(line, at);
            }
            if (state == State.LINE_COMMENT) {
                state = State.CODE;
            }
            code.add(lineCode.toString());
            comments.add(lineComment.toString());
            literals.add(lineLiteral.toString());
        }

        private int step(String line, int at) {
            return switch (state) {
                case CODE -> inCode(line, at);
                case LINE_COMMENT -> {
                    lineComment.append(line, at, line.length());
                    yield line.length();
                }
                case BLOCK_COMMENT -> until(line, at, "*/", lineComment);
                case TEXT_BLOCK -> until(line, at, "\"\"\"", lineLiteral);
                case STRING -> inLiteral(line, at, '"');
                case CHARACTER -> inLiteral(line, at, '\'');
            };
        }

        private int inCode(String line, int at) {
            if (line.startsWith("//", at)) {
                state = State.LINE_COMMENT;
                return at + 2;
            }
            if (line.startsWith("/*", at)) {
                state = State.BLOCK_COMMENT;
                return at + 2;
            }
            if (line.startsWith("\"\"\"", at)) {
                state = State.TEXT_BLOCK;
                return at + 3;
            }
            char next = line.charAt(at);
            if (next == '"' || next == '\'') {
                state = next == '"' ? State.STRING : State.CHARACTER;
                lineCode.append(' ');
                return at + 1;
            }
            lineCode.append(next);
            return at + 1;
        }

        private int until(String line, int at, String end, StringBuilder part) {
            int found = line.indexOf(end, at);
            if (found < 0) {
                part.append(line, at, line.length()).append(' ');
                return line.length();
            }
            part.append(line, at, found).append(' ');
            state = State.CODE;
            return found + end.length();
        }

        private int inLiteral(String line, int at, char quote) {
            char next = line.charAt(at);
            if (next == '\\' && at + 1 < line.length()) {
                lineLiteral.append(next).append(line.charAt(at + 1));
                return at + 2;
            }
            if (next == quote) {
                lineLiteral.append(' ');
                state = State.CODE;
                return at + 1;
            }
            lineLiteral.append(next);
            return at + 1;
        }
    }
}
