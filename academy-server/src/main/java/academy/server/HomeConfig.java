package academy.server;

import academy.core.home.AcademyHome;
import academy.core.home.AcademyHomeResolver;
import academy.core.redact.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.Path;

/**
 * The academy home, resolved once (technical design 6.1). The system-property lookup reads
 * Spring's {@link Environment}, so command-line arguments and test properties count as well;
 * the environment-variable lookup reads the real environment.
 */
@Configuration(proxyBeanMethods = false)
public class HomeConfig {

    private static final Logger LOG = LoggerFactory.getLogger(HomeConfig.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    /** The academy home, first match wins; any home but the default is logged as a development profile. */
    @Bean
    public AcademyHome academyHome(Environment environment) {
        AcademyHomeResolver.Inputs inputs = new AcademyHomeResolver.Inputs(environment::getProperty, System::getenv,
                Path.of(System.getProperty("user.dir")), Path.of(System.getProperty("user.home")));
        AcademyHome home = new AcademyHomeResolver(inputs, new HomeWarningLog()).resolve();
        if (!home.isDefault()) {
            LOG.warn("DEV PROFILE (development profile): {}", REDACTOR.redact(home.path().toString()));
        }
        return home;
    }
}
