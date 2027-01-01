package academy.server;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The server listens on loopback only (security spec SECURITY-01). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BindAddressIT {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    /**
     * SECURITY-01, read as "not reachable" rather than literally "connection refused", because some
     * machines silently drop connections to closed ports instead of refusing them: the
     * server's port is not reachable through any non-loopback address of this machine; it behaves
     * exactly like a closed port there. Some stacks refuse a closed port, some (a stealth firewall,
     * a VPN tunnel) drop the attempt silently; either way the server's port must fail the same way.
     *
     * <p>Positive control, in the same test: a listener bound to the wildcard address stays open
     * on another port for the whole comparison and must accept a connection on every address
     * used, before and after the server port is tried. An address where that listener is not
     * reachable proves nothing; it is reported and not used. With no usable address the test is
     * skipped with a reason, never passed.
     */
    @TestCase("SECURITY-01")
    @Test
    void nonLoopbackAddressesRefuseTheConnection() throws IOException {
        try (Socket loopback = new Socket()) {
            loopback.connect(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 2000);
            assertThat(loopback.isConnected()).as("control: 127.0.0.1 accepts").isTrue();
        }
        List<InetAddress> addresses = nonLoopbackAddresses();
        Assumptions.assumeFalse(addresses.isEmpty(),
                "this machine has no non-loopback address that is up, so SECURITY-01 cannot be exercised here");

        int closedPort = knownClosedPort();
        List<InetAddress> usable = new ArrayList<>();
        List<String> unusable = new ArrayList<>();
        List<String> results = new ArrayList<>();
        try (ServerSocket wildcard = new ServerSocket(0)) {
            int open = wildcard.getLocalPort();
            for (InetAddress address : addresses) {
                String control = outcome(address, open);
                if (!control.equals(CONNECTED)) {
                    unusable.add(address.getHostAddress() + " (wildcard listener: " + control + ")");
                    continue;
                }
                usable.add(address);
                String closed = outcome(address, closedPort);
                String server = outcome(address, port);
                results.add(address.getHostAddress() + ": wildcard " + control + ", closed port " + closed
                        + ", server port " + server);
                assertThat(closed).as("known-closed port %d on %s", closedPort, address.getHostAddress())
                        .isNotEqualTo(CONNECTED);
                assertThat(server).as("server port %d on %s must fail exactly like the closed port %d",
                                port, address.getHostAddress(), closedPort)
                        .isNotEqualTo(CONNECTED).isEqualTo(closed);
                assertThat(outcome(address, open)).as("positive control on %s, after the server port was tried",
                        address.getHostAddress()).isEqualTo(CONNECTED);
            }
        }
        System.out.println("SECURITY-01: addresses where the wildcard listener is not reachable, not used: "
                + unusable);
        Assumptions.assumeFalse(usable.isEmpty(), "no non-loopback address of this machine reaches a wildcard"
                + " listener, so SECURITY-01 cannot be exercised here; unusable: " + unusable);
        System.out.println("SECURITY-01: the server port fails like a closed port on every usable address: " + results);
    }

    private static int knownClosedPort() throws IOException {
        try (ServerSocket probe = new ServerSocket(0)) {
            return probe.getLocalPort();
        }
    }

    private static final String CONNECTED = "connected";

    private static String outcome(InetAddress address, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 1500);
            return CONNECTED;
        } catch (ConnectException _) {
            return "refused";
        } catch (java.net.SocketTimeoutException _) {
            return "no answer";
        } catch (IOException other) {
            return other.getClass().getSimpleName();
        }
    }

    private static List<InetAddress> nonLoopbackAddresses() throws SocketException {
        List<InetAddress> addresses = new ArrayList<>();
        for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp() || nic.isLoopback()) {
                continue;
            }
            for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                if (!address.isLoopbackAddress()) {
                    addresses.add(address);
                }
            }
        }
        return addresses;
    }
}
