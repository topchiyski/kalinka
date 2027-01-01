package academy.server.ide;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A stand-in for an IDE program, run as its own process: it writes down what it received (its arguments, two
 * environment variables, its standard input and its working folder), then floods its output and ends with exit
 * code 0. Arguments: the record file, the IDE program the server chose, then the arguments that program would get.
 */
final class FakeIde {

    private static final String ABSENT = "(absent)";
    /** From this class's name to the first IDE argument: the class, the record file and the program. */
    private static final int WORDS_FROM_CLASS_TO_PROGRAM = 3;
    private static final int FLOOD_BYTES = 1 << 20;
    private static final Duration INPUT_WAIT = Duration.ofSeconds(3);

    private FakeIde() {
    }

    public static void main(String[] arguments) throws Throwable {
        Path record = Path.of(arguments[0]);
        List<String> lines = new ArrayList<>();
        lines.add("program\t" + arguments[1]);
        Optional<List<String>> fromCommandLine = argumentsFromTheCommandLine();
        lines.add("source\t" + (fromCommandLine.isPresent() ? "command line" : "java"));
        fromCommandLine.orElseGet(() -> Arrays.asList(arguments).subList(2, arguments.length))
                .forEach(argument -> lines.add("argument\t" + argument));
        lines.add("ELECTRON_RUN_AS_NODE\t" + variableOrAbsent("ELECTRON_RUN_AS_NODE"));
        lines.add("NODE_OPTIONS\t" + variableOrAbsent("NODE_OPTIONS"));
        lines.add("input\t" + (inputEnds() ? "ended" : "open"));
        lines.add("folder\t" + Path.of("").toAbsolutePath());
        Files.write(record, lines, StandardCharsets.UTF_8);
        flood(System.out);
        flood(System.err);
    }

    /** Reads a record file a fake IDE wrote. */
    static FakeIdeRecord read(Path record) throws IOException {
        List<String> lines = Files.readAllLines(record, StandardCharsets.UTF_8);
        return new FakeIdeRecord(field(lines, "program").orElseThrow(), fields(lines, "argument"),
                field(lines, "source").orElseThrow(),
                field(lines, "ELECTRON_RUN_AS_NODE").filter(found -> !found.equals(ABSENT)),
                field(lines, "NODE_OPTIONS").filter(found -> !found.equals(ABSENT)),
                field(lines, "input").orElseThrow().equals("ended"), Path.of(field(lines, "folder").orElseThrow()));
    }

    /** Splits a Windows command line as the system's CommandLineToArgvW does, outside the program name. */
    static List<String> windowsWords(String commandLine) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean quoted = false;
        boolean inWord = false;
        int backslashes = 0;
        for (char next : commandLine.toCharArray()) {
            if (next == '\\') {
                backslashes++;
                inWord = true;
                continue;
            }
            if (next == '"') {
                // 2n backslashes and a quote: n backslashes, and the quote opens or closes. 2n+1: a literal quote.
                word.append("\\".repeat(backslashes / 2));
                if (backslashes % 2 == 1) {
                    word.append('"');
                } else {
                    quoted = !quoted;
                }
                backslashes = 0;
                inWord = true;
                continue;
            }
            word.append("\\".repeat(backslashes));
            backslashes = 0;
            if ((next == ' ' || next == '\t') && !quoted) {
                if (inWord) {
                    words.add(word.toString());
                    word.setLength(0);
                    inWord = false;
                }
                continue;
            }
            word.append(next);
            inWord = true;
        }
        word.append("\\".repeat(backslashes));
        if (inWord) {
            words.add(word.toString());
        }
        return words;
    }

    private static Optional<List<String>> argumentsFromTheCommandLine() throws Throwable {
        // A Java program on Windows decodes its arguments in the system code page and can lose letters; a native IDE
        // reads the command line the system keeps in wide characters, so the fake IDE reads that one too.
        // Its class path holds the test classes only, so it reads the system's name itself.
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            return Optional.empty();
        }
        List<String> words = windowsWords(windowsCommandLine());
        int afterProgram = words.indexOf(FakeIde.class.getName()) + WORDS_FROM_CLASS_TO_PROGRAM;
        return Optional.of(words.subList(afterProgram, words.size()));
    }

    private static String windowsCommandLine() throws Throwable {
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            MemorySegment function = SymbolLookup.libraryLookup("kernel32", arena).find("GetCommandLineW")
                    .orElseThrow();
            MethodHandle getCommandLine = linker.downcallHandle(function, FunctionDescriptor.of(ValueLayout.ADDRESS));
            MemorySegment text = (MemorySegment) getCommandLine.invokeExact();
            return text.reinterpret(Long.MAX_VALUE).getString(0, StandardCharsets.UTF_16LE);
        }
    }

    private static String variableOrAbsent(String name) {
        String setting = System.getenv(name);
        return setting == null ? ABSENT : setting;
    }

    private static boolean inputEnds() throws InterruptedException {
        // An input left open as a pipe never ends: the read blocks, and the wait below runs out.
        AtomicInteger first = new AtomicInteger(Integer.MIN_VALUE);
        Thread reader = Thread.ofPlatform().daemon().start(() -> {
            try {
                first.set(System.in.read());
            } catch (IOException unreadable) {
                first.set(Integer.MAX_VALUE);
            }
        });
        reader.join(INPUT_WAIT);
        return first.get() == -1;
    }

    private static void flood(PrintStream output) {
        // More than any pipe buffer holds: a parent that kept the pipe and never read it would stop this process here.
        output.write(new byte[FLOOD_BYTES], 0, FLOOD_BYTES);
        output.flush();
    }

    private static Optional<String> field(List<String> lines, String key) {
        return lines.stream().filter(line -> line.startsWith(key + "\t")).findFirst()
                .map(line -> line.substring(key.length() + 1));
    }

    private static List<String> fields(List<String> lines, String key) {
        return lines.stream().filter(line -> line.startsWith(key + "\t"))
                .map(line -> line.substring(key.length() + 1)).toList();
    }
}
