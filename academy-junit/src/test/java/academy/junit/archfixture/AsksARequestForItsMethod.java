package academy.junit.archfixture;

/**
 * Keeps TEST-CONDITION-ARCHITECTURE-17: asks a request for its HTTP method, a call named getMethod on a type that is
 * not Class, so it is no reflection. Never run.
 */
public class AsksARequestForItsMethod {

    String verbOf(Request request) {
        return request.getMethod();
    }

    record Request(String verb) {

        String getMethod() {
            return verb;
        }
    }
}
