package academy.core.log;

/** What {@link LogArchive#reset} did: {@link ResetDone}, or {@link ResetRefused} with nothing changed. */
public sealed interface ResetOutcome permits ResetDone, ResetRefused {
}
