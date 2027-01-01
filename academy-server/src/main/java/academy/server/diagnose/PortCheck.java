package academy.server.diagnose;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;

/**
 * Tells whether Kalinka's port on this computer is free. It is the only network code of the diagnose command, and it
 * connects to 127.0.0.1 and nowhere else.
 */
final class PortCheck {

    /** Kalinka's port. */
    static final int PORT = 8080;

    /** 127.0.0.1, given as its four bytes, so no name is ever looked up. */
    static final InetAddress LOOPBACK = loopback();

    private static final int WAIT_MILLIS = 500;

    private PortCheck() {
    }

    /** True when nothing answers on 127.0.0.1:8080. */
    static boolean isFree() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(LOOPBACK, PORT), WAIT_MILLIS);
            return false;
        } catch (IOException nothingAnswers) {
            return true;
        }
    }

    private static InetAddress loopback() {
        try {
            return InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        } catch (UnknownHostException impossible) {
            // getByAddress throws only for an array that is not 4 or 16 bytes long.
            throw new IllegalStateException("four bytes are always an IPv4 address", impossible);
        }
    }
}
