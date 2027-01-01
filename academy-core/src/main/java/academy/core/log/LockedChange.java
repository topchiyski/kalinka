package academy.core.log;

import java.io.IOException;

/** A change to the event log's file that {@link EventLog#whileLocked} runs while both of its locks are held. */
interface LockedChange<Result> {

    /** Makes the change; its result is what {@code whileLocked} returns. */
    Result run() throws IOException;
}
