package academy.core.event;

/**
 * A {@code plan.set} line that sets no plan: it names no days and no zone, or names them in a way this version
 * cannot read. It is never a corrupt line, so the event still counts as seen.
 *
 * @param reason what the line lacks or holds, for one warning
 */
public record NoPlan(String reason) implements WeeklyPlan {

    /** The reason for a line with the envelope only, as {@code plan.set} was written before it carried a plan. */
    public static final String ENVELOPE_ONLY = "the line names no days and no zone";

    public NoPlan {
        reason = Checks.text(reason, "reason");
    }
}
