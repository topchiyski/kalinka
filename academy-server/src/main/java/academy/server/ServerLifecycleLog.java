package academy.server;

import academy.core.home.AcademyHome;
import academy.core.redact.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Writes the server's start and stop lines: the version, the academy home with the user's home as "~", the port and
 * the profile. Spring Boot's own start line names the user and the working folder, so it is turned off.
 */
@Component
class ServerLifecycleLog {

    private static final Logger LOG = LoggerFactory.getLogger(ServerLifecycleLog.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    private final AcademyHome home;

    ServerLifecycleLog(AcademyHome home) {
        this.home = home;
    }

    /** The server answers requests: one start line. */
    @EventListener
    public void ready(ApplicationReadyEvent event) {
        started(event.getApplicationContext().getEnvironment().getProperty("local.server.port", "none"));
    }

    /** The server is stopping: one stop line. */
    @EventListener
    public void closed(ContextClosedEvent event) {
        stopped();
    }

    void started(String port) {
        LOG.info("Kalinka server started: version {}, academy home {}, port {}, profile {}", version(),
                REDACTOR.redact(home.path().toString()), port, home.isDefault() ? "default" : "development");
    }

    void stopped() {
        LOG.info("Kalinka server stopped");
    }

    private static String version() {
        return Optional.ofNullable(ServerLifecycleLog.class.getPackage().getImplementationVersion())
                .orElse("not known");
    }
}
