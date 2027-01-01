package academy.junit.grading;

import academy.junit.StubServer;
import academy.junit.spi.ServerUrl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** HttpTarget's own edges that the end-to-end tests do not reach. */
class HttpTargetTest {

    StubServer stub;
    HttpTarget target;

    @BeforeEach
    void startTheStub() {
        stub = StubServer.start();
        target = new HttpTarget(ServerUrl.parse(stub.url()));
    }

    @AfterEach
    void stopTheStub() {
        Thread.interrupted();
        stub.close();
    }

    @Test
    void anInterruptedListingIsTrouble() {
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> target.bugsOf("rest-assured/01-first-request/exercise-1"))
                .isInstanceOf(ShelfTrouble.class);
    }

    @Test
    void anInterruptedListingKeepsTheInterruptForTheCaller() {
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> target.bugsOf("rest-assured/01-first-request/exercise-1"));

        assertThat(Thread.currentThread().isInterrupted()).as("the thread is still interrupted").isTrue();
    }
}
