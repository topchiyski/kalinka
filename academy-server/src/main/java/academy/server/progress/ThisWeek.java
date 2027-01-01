package academy.server.progress;

/**
 * The current week of the weekly rhythm, in the learner's time zone.
 *
 * @param plannedDays  how many days the learner's plan names
 * @param practiceDays the days of this week with at least one test run or lesson opened, any day of the week
 */
public record ThisWeek(int plannedDays, int practiceDays) {
}
