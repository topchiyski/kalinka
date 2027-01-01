package academy.server.progress;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One bug verdict in the progress view. {@code hint} is left out when there is none, so the
 * view never carries nulls; a hidden bug never has one (GRADER-RULE-5).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BugView(String id, String verdict, boolean hidden, String hint) {
}
