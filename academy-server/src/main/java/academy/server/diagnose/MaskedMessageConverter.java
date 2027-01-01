package academy.server.diagnose;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * The message part of a kalinka.log line, masked: a home path, a user name or a secret that a line carries never
 * reaches the file, whoever wrote the line.
 */
public final class MaskedMessageConverter extends ClassicConverter {

    private static final Masker MASKER = Masker.forThisComputer();

    @Override
    public String convert(ILoggingEvent event) {
        String message = event.getFormattedMessage();
        return message == null ? "" : MASKER.mask(message);
    }
}
