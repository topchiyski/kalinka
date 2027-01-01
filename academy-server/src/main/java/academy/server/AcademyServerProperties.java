package academy.server;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Server settings under {@code academy.*}. The home itself ({@code academy.home}) is read by
 * {@link HomeConfig} through the resolver, not bound here.
 *
 * @param ingest the event log poll
 * @param sse    the live stream
 */
@ConfigurationProperties("academy")
public record AcademyServerProperties(@DefaultValue Ingest ingest, @DefaultValue Sse sse) {

    /**
     * The event log poll.
     *
     * @param pollInterval how often the log is read without a notify (TEST-CONDITION-API-03), default 2 s
     */
    public record Ingest(@DefaultValue("2s") Duration pollInterval) {
    }

    /**
     * The live stream.
     *
     * @param heartbeat how often an open stream gets a ": ping" comment (TEST-CONDITION-SSE-04), default 15 s
     */
    public record Sse(@DefaultValue("15s") Duration heartbeat) {
    }
}
