package academy.server.ide;

/** The outcome of checking a requested course file: a file the IDE may open, or the reason it may not. */
sealed interface FileCheck permits OpenableFile, Refusal {
}
