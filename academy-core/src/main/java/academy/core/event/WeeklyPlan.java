package academy.core.event;

/**
 * What a {@code plan.set} line says: a {@link Rhythm} the learner chose, or {@link NoPlan} when the line names
 * none or names one this version cannot read.
 */
public sealed interface WeeklyPlan permits Rhythm, NoPlan {
}
