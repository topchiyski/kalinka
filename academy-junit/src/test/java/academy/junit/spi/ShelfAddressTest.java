package academy.junit.spi;

import academy.junit.StubServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Where the lesson tests find the Shelf: what answers on the default address decides, once, and
 * an explicit academy.server.url always wins. The in-process Shelf is the real one.
 */
class ShelfAddressTest {

    static final String NO_SERVER = "Kalinka: no server is running, so your tests use a built-in copy of the Shelf."
            + " Your results are saved and show in the browser when you start ./academy (on Windows: academy.cmd).";
    static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    final List<String> notes = new CopyOnWriteArrayList<>();
    final List<String> warnings = new CopyOnWriteArrayList<>();
    final List<ShelfAddress> made = new ArrayList<>();
    final List<StubServer> stubs = new ArrayList<>();
    String previousUrl;

    @BeforeEach
    void noExplicitAddress() {
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.clearProperty(ServerUrl.PROPERTY);
    }

    @AfterEach
    void cleanUp() {
        made.forEach(ShelfAddress::close);
        stubs.forEach(StubServer::close);
        ShelfAddress.useTheJvmDefault();
        if (previousUrl != null) {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
    }

    ShelfAddress address(String defaultAddress, String shelfClass) {
        ShelfAddress address = new ShelfAddress(ServerUrl.parse(defaultAddress), shelfClass, notes::add, warnings::add);
        made.add(address);
        return address;
    }

    ShelfAddress address(String defaultAddress) {
        return address(defaultAddress, ShelfAddress.IN_PROCESS_SHELF);
    }

    StubServer stub() {
        StubServer stub = StubServer.start();
        stubs.add(stub);
        return stub;
    }

    static String nothingListening() {
        return "http://127.0.0.1:" + StubServer.closedPort();
    }

    static int statusOfBookOne(ServerUrl url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url.base() + "/shelf/books/1")).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Nested
    class TheDefaultAddress {

        @Test
        void theKalinkaServerThereIsUsed() {
            StubServer kalinka = stub();
            kalinka.identifyAs("kalinka");

            ServerUrl url = address(kalinka.url()).url();

            assertThat(url.base()).as("address").isEqualTo(kalinka.url());
            assertThat(notes).as("notes").isEmpty();
            assertThat(warnings).as("warnings").isEmpty();
        }

        @Test
        void theCheckIsOneGetOfTheHealthEndpointWithoutCredentials() {
            StubServer kalinka = stub();
            kalinka.identifyAs("kalinka");

            address(kalinka.url()).url();

            assertThat(kalinka.requests()).as("requests the check sent").singleElement().satisfies(request -> {
                assertThat(request.method()).as("method").isEqualTo("GET");
                assertThat(request.path()).as("path").isEqualTo("/actuator/health");
                assertThat(request.header("Authorization")).as("Authorization").isEmpty();
            });
        }

        @Test
        void withNothingThereTheShelfStartsInProcessWithOneNote() throws Exception {
            ShelfAddress address = address(nothingListening());

            ServerUrl url = address.url();

            assertThat(address.serverAddress()).as("server address while in process").isEmpty();
            assertThat(statusOfBookOne(url)).as("GET /shelf/books/1 on the in-process Shelf").isEqualTo(200);
            assertThat(notes).as("notes").containsExactly(NO_SERVER);
            assertThat(warnings).as("warnings").isEmpty();
        }

        @Test
        void anotherProgramThereStartsTheShelfWithOneWarningThatNamesTheAddress() {
            StubServer other = stub();
            ShelfAddress address = address(other.url());

            ServerUrl url = address.url();

            assertThat(url.base()).as("address").isNotEqualTo(other.url());
            assertThat(address.serverAddress()).as("server address while in process").isEmpty();
            assertThat(warnings).as("warnings").containsExactly("Kalinka: a program that is not Kalinka answers at "
                    + other.url() + ", so your tests use a built-in copy of the Shelf. To see your progress in the"
                    + " browser, stop that program and start ./academy (on Windows: academy.cmd).");
            assertThat(notes).as("notes").isEmpty();
        }

        @Test
        void anotherNameInTheIdentityHeaderIsAnotherProgram() {
            StubServer other = stub();
            other.identifyAs("someone-else");
            ShelfAddress address = address(other.url());

            address.url();

            assertThat(address.serverAddress()).as("server address while in process").isEmpty();
            assertThat(warnings).as("warnings").hasSize(1);
        }

        @Test
        void aProgramThatNeverAnswersIsAnotherProgram() throws IOException {
            try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                ShelfAddress address = address("http://127.0.0.1:" + silent.getLocalPort());

                address.url();

                assertThat(address.serverAddress()).as("server address while in process").isEmpty();
                assertThat(warnings).as("warnings").singleElement().asString()
                        .contains("127.0.0.1:" + silent.getLocalPort());
            }
        }

        @Test
        void isCheckedOnceAndTheAnswerIsKept() {
            ShelfAddress address = address(nothingListening());

            ServerUrl first = address.url();
            ServerUrl second = address.url();

            assertThat(second).as("second address").isEqualTo(first);
            assertThat(notes).as("notes").hasSize(1);
        }

        @Test
        void anInterruptedCheckFailsAndKeepsTheInterrupt() {
            ShelfAddress address = address(stub().url());
            Thread.currentThread().interrupt();

            assertThatThrownBy(address::url).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("interrupted");
            assertThat(Thread.interrupted()).as("interrupt flag kept").isTrue();
        }
    }

    @Nested
    class TheInProcessShelf {

        @Test
        void withoutItsClassTheDefaultAddressStaysAndOneMessageSaysHowToStartTheServer() {
            String nothing = nothingListening();
            ShelfAddress address = address(nothing, "academy.shelf.http.NoSuchShelf");

            ServerUrl url = address.url();

            assertThat(url.base()).as("address").isEqualTo(nothing);
            assertThat(address.serverAddress()).as("server address").contains(url);
            assertThat(warnings).as("warnings").containsExactly("Kalinka: no Kalinka server is running at " + nothing
                    + ", and this project cannot start the built-in Shelf. Start the server with ./academy (on Windows:"
                    + " academy.cmd) and run the test again.");
            assertThat(notes).as("notes").isEmpty();
        }

        @Test
        void withoutItsClassAnotherProgramGetsNoRequestAfterTheCheck() {
            StubServer other = stub();
            ShelfAddress address = address(other.url(), "academy.shelf.http.NoSuchShelf");

            assertThatThrownBy(address::url).isInstanceOf(IllegalStateException.class)
                    .hasMessage("Kalinka: no Kalinka server is running at " + other.url() + ", and this project cannot"
                            + " start the built-in Shelf. Start the server with ./academy (on Windows: academy.cmd)"
                            + " and run the test again.");
            assertThat(other.requestsTo("/actuator/health")).as("the check").hasSize(1);
            assertThat(other.requests()).as("every request the other program received").hasSize(1);
            assertThat(warnings).as("warnings").hasSize(1);
        }

        @Test
        void aShelfThatCannotStartFailsWithItsReason() {
            ShelfAddress address = address(nothingListening(), FailingShelf.class.getName());

            assertThatThrownBy(address::url).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("could not start the built-in Shelf").hasRootCauseMessage("no port left");
        }

        @Test
        void aClassWithoutTheMethodsTheEngineCallsFailsAndNamesThem() {
            ShelfAddress address = address(nothingListening(), String.class.getName());

            assertThatThrownBy(address::url).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("java.lang.String does not have the start(), baseUrl() and close() methods");
        }

        @Test
        void closeStopsIt() {
            ShelfAddress address = address(nothingListening());
            ServerUrl url = address.url();

            address.close();

            assertThat(address.hasResolved()).as("resolved after close").isFalse();
            assertThatThrownBy(() -> statusOfBookOne(url)).as("the closed Shelf").isInstanceOf(ConnectException.class);
        }

        @Test
        void afterCloseTheNextRequestChecksAgain() {
            ShelfAddress address = address(nothingListening());
            address.url();
            address.close();

            address.url();

            assertThat(notes).as("notes, one per check").hasSize(2);
        }

        @Test
        void closeForgetsTheKalinkaServerToo() {
            StubServer kalinka = stub();
            kalinka.identifyAs("kalinka");
            ShelfAddress address = address(kalinka.url());
            address.url();

            address.close();

            assertThat(address.hasResolved()).as("resolved after close").isFalse();
        }
    }

    @Nested
    class ForTheWholeJvm {

        @Test
        void anExplicitAddressIsUsedAsItIsAndNothingIsChecked() {
            StubServer explicit = stub();
            System.setProperty(ServerUrl.PROPERTY, explicit.url());

            assertThat(ShelfAddress.resolved().base()).as("address").isEqualTo(explicit.url());
            assertThat(explicit.requests()).as("requests to the explicit address").isEmpty();
        }

        @Test
        void anExplicitAddressThatIsNotValidFailsWithTheLearnerFacingMessage() {
            System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

            assertThatThrownBy(ShelfAddress::resolved).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("the host must be localhost or 127.0.0.1");
        }

        @Test
        void withoutAnExplicitAddressTheJvmsAddressDecides() {
            ShelfAddress address = address(nothingListening());
            ShelfAddress.useForThisJvm(address);

            ServerUrl url = ShelfAddress.resolved();

            assertThat(url).as("address").isEqualTo(address.url());
        }

        @Test
        void endOfRunClosesTheJvmsShelf() {
            ShelfAddress.useForThisJvm(address(nothingListening()));
            ServerUrl url = ShelfAddress.resolved();

            ShelfAddress.endOfRun();

            assertThatThrownBy(() -> statusOfBookOne(url)).as("the closed Shelf").isInstanceOf(ConnectException.class);
        }

        @Test
        void goingBackToTheDefaultClosesTheShelfOfTheTest() {
            ShelfAddress.useForThisJvm(address(nothingListening()));
            ServerUrl url = ShelfAddress.resolved();

            ShelfAddress.useTheJvmDefault();

            assertThatThrownBy(() -> statusOfBookOne(url)).as("the closed Shelf").isInstanceOf(ConnectException.class);
        }

        @Test
        void anAddressCannotBeSwappedOnceTheJvmHasResolved() {
            ShelfAddress.useForThisJvm(address(nothingListening()));
            ShelfAddress.resolved();

            assertThatThrownBy(() -> ShelfAddress.useForThisJvm(address(nothingListening())))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("already resolved");
        }

        @Test
        void aLearnersJvmSaysWhatItDidThroughTheAcademyLogger() {
            List<LogRecord> logged = new CopyOnWriteArrayList<>();
            Handler handler = new KeepingHandler(logged);
            Logger logger = Logger.getLogger("academy.junit");
            logger.addHandler(handler);
            try {
                ShelfAddress nothing = ShelfAddress.logging(ServerUrl.parse(nothingListening()));
                ShelfAddress other = ShelfAddress.logging(ServerUrl.parse(stub().url()));
                made.add(nothing);
                made.add(other);

                nothing.url();
                other.url();

                assertThat(logged).extracting(LogRecord::getLevel).as("levels")
                        .containsExactly(Level.INFO, Level.WARNING);
            } finally {
                logger.removeHandler(handler);
            }
        }
    }

    @Nested
    class TheServerToTell {

        @Test
        void isTheExplicitAddressAsItIsSet() {
            System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

            assertThat(ShelfAddress.serverToTell()).contains("http://example.com:8080");
        }

        @Test
        void isTheKalinkaServerTheTestsUse() {
            StubServer kalinka = stub();
            kalinka.identifyAs("kalinka");
            ShelfAddress.useForThisJvm(address(kalinka.url()));
            ShelfAddress.resolved();

            assertThat(ShelfAddress.serverToTell()).contains(kalinka.url());
        }

        @Test
        void isNoneWhileTheShelfRunsInProcess() {
            ShelfAddress.useForThisJvm(address(nothingListening()));
            ShelfAddress.resolved();

            assertThat(ShelfAddress.serverToTell()).isEmpty();
        }

        @Test
        void isNoneWhenNoAddressMayBeUsed() {
            ShelfAddress.useForThisJvm(address(stub().url(), "academy.shelf.http.NoSuchShelf"));
            assertThatThrownBy(ShelfAddress::resolved).isInstanceOf(IllegalStateException.class);

            assertThat(ShelfAddress.serverToTell()).isEmpty();
        }

        @Test
        void isNoneBeforeTheCheckAndAskingDoesNotCheck() {
            StubServer kalinka = stub();
            kalinka.identifyAs("kalinka");
            ShelfAddress.useForThisJvm(address(kalinka.url()));

            assertThat(ShelfAddress.serverToTell()).as("server to tell").isEmpty();
            assertThat(kalinka.requests()).as("requests to the default address").isEmpty();
        }
    }

    // Keeps every record the academy logger publishes, so a test can read what a learner's JVM said.
    private static final class KeepingHandler extends Handler {

        private final List<LogRecord> kept;

        private KeepingHandler(List<LogRecord> kept) {
            this.kept = kept;
        }

        @Override
        public void publish(LogRecord record) {
            kept.add(record);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
