package academy.server.archfixture;

import java.io.IOException;
import java.net.URI;
import java.net.URLConnection;

/** Breaks the online rule: a server class other than the clip fetcher that opens a connection. Never run. */
public class GoesOnline {

    URLConnection ask(URI address) throws IOException {
        return address.toURL().openConnection();
    }
}
