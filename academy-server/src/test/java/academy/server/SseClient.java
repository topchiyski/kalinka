package academy.server;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A minimal Server-Sent Events client for tests, over a raw socket so closing it is immediate:
 * connects to {@code /api/stream} with {@code Host: localhost:<port>}, decodes the chunked body,
 * parses events and comments on a background thread, and records whether the server ended the
 * stream cleanly (the final zero-length chunk).
 */
public final class SseClient implements AutoCloseable {

    /** One parsed event; for a comment, {@code comment} holds its text and the other fields are null. */
    public record SseEvent(String name, String id, String data, String comment) {
        public boolean isComment() {
            return comment != null;
        }
    }

    private final BlockingQueue<SseEvent> queue = new LinkedBlockingQueue<>();
    private final List<SseEvent> all = Collections.synchronizedList(new ArrayList<>());
    private final Socket socket;
    private final InputStream in;
    private final int status;
    private final String contentType;
    private final boolean chunked;
    private final Thread reader;
    private final ByteArrayOutputStream line = new ByteArrayOutputStream();
    private String name;
    private String id;
    private StringBuilder data;
    private volatile boolean endedByServer;
    private volatile boolean closedByClient;
    private volatile Throwable failure;

    private SseClient(int port, String lastEventId) throws IOException {
        socket = new Socket(InetAddress.getLoopbackAddress(), port);
        socket.setSoTimeout(0);
        StringBuilder request = new StringBuilder("GET /api/stream HTTP/1.1\r\nHost: localhost:" + port
                + "\r\nAccept: text/event-stream\r\n");
        if (lastEventId != null) {
            request.append("Last-Event-ID: ").append(lastEventId).append("\r\n");
        }
        request.append("\r\n");
        OutputStream out = socket.getOutputStream();
        out.write(request.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
        in = new BufferedInputStream(socket.getInputStream());
        String statusLine = readHeadLine();
        status = Integer.parseInt(statusLine.split(" ")[1]);
        String type = "";
        boolean isChunked = false;
        for (String header = readHeadLine(); !header.isEmpty(); header = readHeadLine()) {
            String lower = header.toLowerCase(Locale.ROOT);
            if (lower.startsWith("content-type:")) {
                type = header.substring(header.indexOf(':') + 1).trim();
            } else if (lower.startsWith("transfer-encoding:") && lower.contains("chunked")) {
                isChunked = true;
            }
        }
        contentType = type;
        chunked = isChunked;
        reader = Thread.ofPlatform().daemon().name("sse-client").start(this::read);
    }

    /** Connects and reads the response head. */
    public static SseClient connect(int port, String lastEventId) {
        try {
            return new SseClient(port, lastEventId);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public int status() {
        return status;
    }

    public String contentType() {
        return contentType;
    }

    /** The next event that is not a comment, or an AssertionError when none arrives in time. */
    public SseEvent next(Duration max) {
        long deadline = System.nanoTime() + max.toNanos();
        while (true) {
            long left = deadline - System.nanoTime();
            SseEvent event;
            try {
                event = left <= 0 ? null : queue.poll(left, TimeUnit.NANOSECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
            if (event == null) {
                throw new AssertionError("no SSE event within " + max.toMillis() + " ms; received so far: " + received());
            }
            if (!event.isComment()) {
                return event;
            }
        }
    }

    /** Every event and comment received so far. */
    public List<SseEvent> received() {
        synchronized (all) {
            return List.copyOf(all);
        }
    }

    /** True once the server ended the stream normally (the final zero-length chunk). */
    public boolean endedByServer() {
        return endedByServer;
    }

    public Throwable failure() {
        return failure;
    }

    @Override
    public void close() {
        closedByClient = true;
        try {
            socket.close();
        } catch (IOException _) {
            // closing anyway
        }
    }

    private void read() {
        try {
            if (!chunked) {
                int next;
                while ((next = in.read()) >= 0) {
                    feed(next);
                }
                return;
            }
            while (true) {
                String sizeLine = readHeadLine();
                int size = Integer.parseInt(sizeLine.split(";")[0].trim(), 16);
                if (size == 0) {
                    endedByServer = true;
                    return;
                }
                for (int count = 0; count < size; count++) {
                    int next = in.read();
                    if (next < 0) {
                        throw new IOException("stream cut inside a chunk");
                    }
                    feed(next);
                }
                readHeadLine();
            }
        } catch (IOException | RuntimeException broken) {
            if (!closedByClient) {
                failure = broken;
            }
        }
    }

    private void feed(int next) {
        if (next != '\n') {
            line.write(next);
            return;
        }
        String text = line.toString(StandardCharsets.UTF_8);
        line.reset();
        if (text.endsWith("\r")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.isEmpty()) {
            if (data != null || name != null || id != null) {
                emit(new SseEvent(name, id, data == null ? null : data.toString(), null));
            }
            name = null;
            id = null;
            data = null;
        } else if (text.startsWith(":")) {
            emit(new SseEvent(null, null, null, text.substring(1)));
        } else {
            int colon = text.indexOf(':');
            String field = colon < 0 ? text : text.substring(0, colon);
            String value = colon < 0 ? "" : text.substring(colon + 1);
            if (value.startsWith(" ")) {
                value = value.substring(1);
            }
            switch (field) {
                case "event" -> name = value;
                case "id" -> id = value;
                case "data" -> data = data == null ? new StringBuilder(value) : data.append('\n').append(value);
                default -> {
                }
            }
        }
    }

    private void emit(SseEvent event) {
        all.add(event);
        queue.add(event);
    }

    private String readHeadLine() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int next;
        while ((next = in.read()) >= 0) {
            if (next == '\n') {
                break;
            }
            if (next != '\r') {
                bytes.write(next);
            }
        }
        if (next < 0 && bytes.size() == 0) {
            throw new IOException("end of stream");
        }
        return bytes.toString(StandardCharsets.ISO_8859_1);
    }
}
