package academy.server.diagnose;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * The environment.txt of a bundle: the operating system, the Java version, the IDE, whether port 8080 is free and
 * whether a proxy is set. Nothing else: no environment variable, no proxy address, no host name.
 */
final class EnvironmentReport {

    /** What the report says for a value it cannot know; no event names the IDE a test ran in, so the IDE is one. */
    static final String NOT_KNOWN = "not known";

    private static final List<String> PROXY_PROPERTIES = List.of("http.proxyHost", "https.proxyHost", "socksProxyHost");
    private static final List<String> PROXY_VARIABLES = List.of("HTTP_PROXY", "HTTPS_PROXY", "ALL_PROXY",
            "http_proxy", "https_proxy", "all_proxy");

    private final UnaryOperator<String> systemProperty;
    private final UnaryOperator<String> environment;
    private final BooleanSupplier portFree;

    EnvironmentReport(UnaryOperator<String> systemProperty, UnaryOperator<String> environment,
                      BooleanSupplier portFree) {
        this.systemProperty = systemProperty;
        this.environment = environment;
        this.portFree = portFree;
    }

    /** The report of this computer. */
    static EnvironmentReport forThisComputer() {
        return new EnvironmentReport(System::getProperty, System::getenv, PortCheck::isFree);
    }

    /** The report's lines, before masking. */
    String text() {
        return String.join(System.lineSeparator(),
                "operating system: " + property("os.name") + " " + property("os.version"),
                "Java: " + property("java.version"),
                "IDE: " + NOT_KNOWN,
                "port " + PortCheck.PORT + " free: " + portFree.getAsBoolean(),
                "proxy set: " + proxySet()) + System.lineSeparator();
    }

    // Only whether a proxy is set: its address can hold a user name and a password.
    private boolean proxySet() {
        return PROXY_PROPERTIES.stream().anyMatch(name -> isSet(systemProperty.apply(name)))
                || PROXY_VARIABLES.stream().anyMatch(name -> isSet(environment.apply(name)));
    }

    private String property(String name) {
        String value = systemProperty.apply(name);
        return isSet(value) ? value.strip() : NOT_KNOWN;
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }
}
