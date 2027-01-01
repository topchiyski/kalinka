package academy.core.log;

import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Child JVM for TEST-CONDITION-LOG-12. Arguments: log file, ready file, hold milliseconds. Takes the same
 * sentinel lock as {@link EventLog}, writes the ready file, holds the lock, then exits.
 */
public final class LockHolder {

    private LockHolder() {
    }

    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        Path ready = Path.of(args[1]);
        long holdMillis = Long.parseLong(args[2]);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE,
                StandardOpenOption.CREATE);
             FileLock lock = channel.lock(EventLog.SENTINEL_POSITION, 1, false)) {
            Files.writeString(ready, "locked " + lock.position());
            Thread.sleep(holdMillis);
        }
    }
}
