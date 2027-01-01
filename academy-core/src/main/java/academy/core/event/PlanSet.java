package academy.core.event;

/**
 * {@code plan.set}: the learner chose a weekly rhythm (technical design 6.3). The plan's fields are optional in
 * version 1, so a line without them, or with one this version cannot read, holds {@link NoPlan}.
 */
public record PlanSet(Envelope envelope, WeeklyPlan plan) implements Event {

    public static final String TYPE = "plan.set";

    public PlanSet {
        if (envelope == null) {
            throw new IllegalArgumentException("envelope is required");
        }
        if (plan == null) {
            throw new IllegalArgumentException("plan is required: a Rhythm, or NoPlan for a line without one");
        }
    }

    /** A {@code plan.set} with the envelope only, as version 1 wrote it before the line carried a plan. */
    public PlanSet(Envelope envelope) {
        this(envelope, new NoPlan(NoPlan.ENVELOPE_ONLY));
    }

    @Override
    public String type() {
        return TYPE;
    }
}
