package academy.core.log;

/** What {@link LogArchive#undoReset} did: {@link UndoRestored}, or {@link UndoRefused} with nothing lost. */
public sealed interface UndoOutcome permits UndoRestored, UndoRefused {
}
