package academy.server;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** The clock the server reads "now" from, for the current week of the weekly rhythm. */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    /** UTC, so a week starts at the same instant for every learner's server. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
