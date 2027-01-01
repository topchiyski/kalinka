package academy.server.diagnose;

import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** The exception part of a kalinka.log line, its whole cause chain with every frame, masked as the message is. */
public final class MaskedThrowableConverter extends ThrowableProxyConverter {

    private static final Masker MASKER = Masker.forThisComputer();

    @Override
    public String convert(ILoggingEvent event) {
        return MASKER.mask(super.convert(event));
    }
}
