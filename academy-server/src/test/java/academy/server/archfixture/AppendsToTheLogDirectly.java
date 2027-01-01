package academy.server.archfixture;

import academy.core.event.Event;
import academy.core.log.EventLog;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-07: a server class other than ProgressLog that appends to the event log. Never
 * run.
 */
public class AppendsToTheLogDirectly {

    void append(EventLog log, Event event) {
        log.append(event);
    }
}
