package academy.core.redact;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.Random;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Redaction must stay correct once the JIT has compiled it. A case-insensitive regex once
 * missed about 1 in 1,000 non-ASCII Windows homes after warm-up on JDK 25.0.5 (C2 only). This
 * runs Redactor hot on such homes. It is an IT so the mutation gate does not repeat it per mutant;
 * the documents define no test condition ID for it.
 */
class RedactorHotLoopIT {

    static final String LETTERS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
            + "АБЦЧЭЮабцчэю";

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    void caseFlippedWindowsHomesAreRedactedEveryTimeAfterWarmUp() {
        Random random = new Random(42);
        int misses = 0;
        String firstMiss = null;
        for (int round = 0; round < 300_000; round++) {
            StringBuilder user = new StringBuilder();
            int length = 2 + random.nextInt(10);
            for (int letter = 0; letter < length; letter++) {
                user.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
            }
            String home = (char) ('A' + random.nextInt(26)) + ":\\Users\\" + user;
            String result = new Redactor(home).redact(flip(home) + "\\1.2");
            if (!result.equals("~\\1.2")) {
                misses++;
                if (firstMiss == null) {
                    firstMiss = home + " -> " + result;
                }
            }
        }
        assertThat(misses).as("first miss: %s", firstMiss).isZero();
    }

    static String flip(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().forEach(cp -> out.appendCodePoint(Character.isUpperCase(cp) ? Character.toLowerCase(cp) : Character.toUpperCase(cp)));
        return out.toString();
    }
}
