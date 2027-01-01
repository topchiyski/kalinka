package academy.server.ide;

/** A requested course file the IDE may not open, and why. */
record Refusal(Reason reason) implements FileCheck {
}
