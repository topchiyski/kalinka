package academy.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A tiny HTTP/1.1 client over a raw socket, so tests can send exact {@code Host} and
 * {@code Origin} values and unnormalized paths (java.net.http.HttpClient refuses to set Host
 * and normalizes some paths). Every request carries {@code Connection: close}; the response is
 * read to the end of the stream.
 */
public final class RawHttp {

    /** A response: status, headers by lower-case name, and the body bytes as sent (chunked bodies are decoded). */
    public record Response(int status, Map<String, List<String>> headers, byte[] body) {

        public String header(String name) {
            List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
            return values == null ? null : values.getFirst();
        }

        public boolean hasHeaderStartingWith(String prefix) {
            String lower = prefix.toLowerCase(Locale.ROOT);
            return headers.keySet().stream().anyMatch(header -> header.startsWith(lower));
        }

        public String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private final int port;

    public RawHttp(int port) {
        this.port = port;
    }

    /** Sends {@code method target} with {@code Host: localhost:<port>} plus {@code headers} ("Name: value"). */
    public Response send(String method, String target, String... headers) throws IOException {
        List<String> all = new ArrayList<>();
        all.add("Host: localhost:" + port);
        all.addAll(List.of(headers));
        return sendExact(method, target, null, all.toArray(String[]::new));
    }

    /**
     * Sends exactly these header lines (no Host is added; pass {@code null} body for none). A
     * header given as "Host" here replaces the default.
     */
    public Response sendExact(String method, String target, String body, String... headers) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(10_000);
            StringBuilder request = new StringBuilder();
            request.append(method).append(' ').append(target).append(" HTTP/1.1\r\n");
            for (String header : headers) {
                request.append(header).append("\r\n");
            }
            byte[] bodyBytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            if (body != null) {
                request.append("Content-Length: ").append(bodyBytes.length).append("\r\n");
            }
            request.append("Connection: close\r\n\r\n");
            OutputStream out = socket.getOutputStream();
            out.write(request.toString().getBytes(StandardCharsets.ISO_8859_1));
            out.write(bodyBytes);
            out.flush();
            return parse(socket.getInputStream().readAllBytes());
        }
    }

    /** Parses a complete raw HTTP response. */
    public static Response parse(byte[] raw) {
        int split = indexOf(raw, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
        if (split < 0) {
            throw new IllegalStateException("no complete HTTP head in: " + new String(raw, StandardCharsets.ISO_8859_1));
        }
        String head = new String(raw, 0, split, StandardCharsets.ISO_8859_1);
        String[] lines = head.split("\r\n");
        int status = Integer.parseInt(lines[0].split(" ")[1]);
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (int index = 1; index < lines.length; index++) {
            int colon = lines[index].indexOf(':');
            headers.computeIfAbsent(lines[index].substring(0, colon).trim().toLowerCase(Locale.ROOT),
                            _ -> new ArrayList<>())
                    .add(lines[index].substring(colon + 1).trim());
        }
        byte[] body = java.util.Arrays.copyOfRange(raw, split + 4, raw.length);
        List<String> encoding = headers.get("transfer-encoding");
        if (encoding != null && encoding.getFirst().equalsIgnoreCase("chunked")) {
            body = dechunk(body);
        }
        return new Response(status, headers, body);
    }

    private static byte[] dechunk(byte[] chunked) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int pos = 0;
        while (pos < chunked.length) {
            int lineEnd = indexOf(chunked, "\r\n".getBytes(StandardCharsets.ISO_8859_1), pos);
            if (lineEnd < 0) {
                break;
            }
            String sizeText = new String(chunked, pos, lineEnd - pos, StandardCharsets.ISO_8859_1).split(";")[0].trim();
            int size = Integer.parseInt(sizeText, 16);
            if (size == 0) {
                break;
            }
            out.write(chunked, lineEnd + 2, size);
            pos = lineEnd + 2 + size + 2;
        }
        return out.toByteArray();
    }

    private static int indexOf(byte[] data, byte[] pattern) {
        return indexOf(data, pattern, 0);
    }

    private static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int start = from; start <= data.length - pattern.length; start++) {
            for (int offset = 0; offset < pattern.length; offset++) {
                if (data[start + offset] != pattern[offset]) {
                    continue outer;
                }
            }
            return start;
        }
        return -1;
    }

    /** Reads whatever arrives on an open stream within {@code millis}; for SSE requests that must not be read to the end. */
    public static byte[] readFor(InputStream in, Socket socket, int millis) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        long deadline = System.currentTimeMillis() + millis;
        byte[] buffer = new byte[4096];
        while (System.currentTimeMillis() < deadline) {
            socket.setSoTimeout((int) Math.max(1, deadline - System.currentTimeMillis()));
            int read;
            try {
                read = in.read(buffer);
            } catch (java.net.SocketTimeoutException _) {
                break;
            }
            if (read < 0) {
                break;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
