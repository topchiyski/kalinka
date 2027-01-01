package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.BindException;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThat;

/** The port check asks 127.0.0.1:8080, and a listener there makes the port busy. */
class PortCheckTest {

    @Test
    @TestCase("SECURITY-28")
    void theCheckedAddressIsTheLoopbackAddressAndKalinkasPort() {
        assertThat(PortCheck.LOOPBACK.getHostAddress()).isEqualTo("127.0.0.1");
        assertThat(PortCheck.PORT).isEqualTo(8080);
    }

    @Test
    @TestCase("SECURITY-28")
    void aListenerOnTheLoopbackPortMakesItBusyAndClosingItFreesIt() throws IOException {
        try (ServerSocket listener = new ServerSocket(PortCheck.PORT, 1, PortCheck.LOOPBACK)) {
            assertThat(PortCheck.isFree()).as("with a listener on 127.0.0.1:%d", listener.getLocalPort()).isFalse();
        } catch (BindException taken) {
            assertThat(PortCheck.isFree()).as("port 8080 held by another program").isFalse();
            Assumptions.abort("port 8080 is held by another program, so the free case cannot be checked: " + taken);
        }

        assertThat(PortCheck.isFree()).as("after the listener closed").isTrue();
    }
}
