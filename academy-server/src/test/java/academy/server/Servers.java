package academy.server;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts a whole server for tests that restart or stop it. The home goes in as a command-line
 * argument, which wins over the build's safety-net system property {@code academy.home}.
 */
public final class Servers {

    private Servers() {
    }

    public static ConfigurableApplicationContext start(Path home, String... extraArgs) {
        List<String> args = new ArrayList<>(List.of("--academy.home=" + home, "--server.port=0"));
        args.addAll(List.of(extraArgs));
        return new SpringApplicationBuilder(AcademyServerApplication.class).run(args.toArray(String[]::new));
    }

    public static int port(ConfigurableApplicationContext context) {
        return Integer.parseInt(context.getEnvironment().getRequiredProperty("local.server.port"));
    }
}
