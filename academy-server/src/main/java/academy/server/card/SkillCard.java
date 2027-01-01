package academy.server.card;

import academy.server.catalog.LessonCatalog;
import academy.server.progress.ItemEvidence;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The answer of {@code GET /api/skill-card}: the evidence a learner may share, counted only from planted bugs really
 * caught. It never names another person, ranks, compares or gives a percentage, and its text claims practice, nothing
 * more. Unearned lessons and an unearned final project are in the answer for the learner, never in the text.
 *
 * @param credit       who made the course, always {@link #CREDIT}
 * @param lessons      one line per lesson, in course order
 * @param finalProject the final project items, counted on their own
 * @param total        the lessons and the final project together
 * @param text         the card in plain lines, for copying
 * @param devProfile   the academy home path when it is not the default, so a test card is never taken for a
 *                     learner's
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record SkillCard(String credit, List<LessonClaim> lessons, FinalProject finalProject, CourseTotal total,
                        String text, Optional<String> devProfile) {

    public static final String CREDIT = "Kalinka, by Stoyan Topchiyski";

    public SkillCard {
        Objects.requireNonNull(credit, "credit");
        lessons = List.copyOf(lessons);
        Objects.requireNonNull(finalProject, "finalProject");
        Objects.requireNonNull(total, "total");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(devProfile, "devProfile");
    }

    /** The card for the lessons in {@code catalog}, from each attempted item's evidence. */
    public static SkillCard from(LessonCatalog catalog, Map<String, ItemEvidence> evidence,
                                 Optional<String> devProfile) {
        List<LessonClaim> lessons = catalog.lessons().stream().map(lesson -> LessonClaim.of(lesson, evidence))
                .toList();
        FinalProject finalProject = FinalProject.of(catalog.lessons(), evidence);
        CourseTotal total = CourseTotal.of(lessons, finalProject);
        return new SkillCard(CREDIT, lessons, finalProject, total, text(lessons, finalProject, total, devProfile),
                devProfile);
    }

    private static String text(List<LessonClaim> lessons, FinalProject finalProject, CourseTotal total,
                               Optional<String> devProfile) {
        List<String> lines = new ArrayList<>();
        if (devProfile.isPresent()) {
            lines.add("DEV PROFILE (development profile): this card was made on a test profile");
        }
        lessons.stream().filter(LessonClaim::earned).forEach(lesson -> lines.add(lesson.claim() + " (caught "
                + lesson.caught() + " of " + lesson.total() + " planted bugs, the hidden ones included)"));
        if (finalProject.earned()) {
            lines.add("Final project: caught " + finalProject.caught() + " of " + finalProject.total()
                    + " bugs, all hidden");
        }
        String claims = total.lessonsEarned() == 1 ? " lesson claim earned." : " lesson claims earned.";
        lines.add("Course total: caught " + total.caught() + " of " + total.total() + " planted bugs, "
                + total.lessonsEarned() + claims);
        lines.add("Practice evidence from my own machine.");
        lines.add(CREDIT);
        return String.join("\n", lines);
    }
}
