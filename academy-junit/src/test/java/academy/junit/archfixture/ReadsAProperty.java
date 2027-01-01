package academy.junit.archfixture;

/** Breaks TEST-CONDITION-ARCHITECTURE-12 with a plain call. Never run. */
public class ReadsAProperty {

    String home() {
        return System.getProperty("user.home");
    }
}
