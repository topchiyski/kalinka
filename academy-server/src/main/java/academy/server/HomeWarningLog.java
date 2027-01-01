package academy.server;

import academy.core.redact.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/**
 * Logs each warning of the academy home resolver, which names the file or the value it skipped, with the user's home
 * part of every path written as "~". It never writes a warning as the resolver gave it.
 */
final class HomeWarningLog implements Consumer<String> {

    private static final Logger LOG = LoggerFactory.getLogger(HomeWarningLog.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    @Override
    public void accept(String warning) {
        LOG.warn("{}", REDACTOR.redact(warning));
    }
}
