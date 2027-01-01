package academy.restassured.content;

import academy.junit.spi.ServerUrl;
import academy.shelf.http.ShelfHttpServer;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gives a content check class its own in-process Shelf, on 127.0.0.1 at a free port, and points the
 * grading engine at it. It runs only where nothing can be recorded or reset: the academy home under
 * target/, no server on localhost:8080 and no academy.server.url set from outside. It never touches
 * a running server.
 */
final class ProofShelf implements BeforeAllCallback {

    private static final Namespace NAMESPACE = Namespace.create(ProofShelf.class);

    /** The Shelf of one check class; JUnit closes it with the class, which points the engine back. */
    private record OwnShelf(ShelfHttpServer server) implements AutoCloseable {

        @Override
        public void close() {
            System.clearProperty(ServerUrl.PROPERTY);
            server.close();
        }
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        Path home = Path.of(System.getProperty("academy.home", ""));
        assertThat(ScaffoldRunner.isUnderTarget(home)).as(() -> "academy.home is " + home
                + "; the content checks run only in the content profile, with the home under target/.").isTrue();
        assertThat(ScaffoldRunner.somethingAnswersOn(ScaffoldCompilesTest.SERVER_PORT))
                .as(ScaffoldCompilesTest.SERVER_ANSWERS).isFalse();
        String outside = System.getProperty(ServerUrl.PROPERTY);
        assertThat(outside).as(() -> ServerUrl.PROPERTY + " is set to " + outside
                + ". The content checks start their own Shelf. Unset it and run the content build again.").isNull();
        ShelfHttpServer server = ShelfHttpServer.start();
        context.getStore(NAMESPACE).put(OwnShelf.class, new OwnShelf(server));
        System.setProperty(ServerUrl.PROPERTY, server.baseUrl());
    }
}
