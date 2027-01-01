package academy.server.ide;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings under {@code academy.ide.*}, read once when the server starts. No request, page or answer can change or
 * read them.
 *
 * @param launchWait           how long an open request waits for the IDE program to end before it answers starting,
 *                             default 10 s; the program is never stopped
 * @param tryUnclickedPrograms whether the finder also uses the IDE programs no real click has proved yet, for the
 *                             click that proves them; default false
 */
@ConfigurationProperties("academy.ide")
record IdeSettings(@DefaultValue("10s") Duration launchWait, @DefaultValue("false") boolean tryUnclickedPrograms) {
}
