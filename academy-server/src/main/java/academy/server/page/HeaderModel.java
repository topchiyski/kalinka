package academy.server.page;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The header of every server-built page: the menu, the server state and the dev profile (technical design 6.7). It
 * holds no word; the page reads every word from messages.properties by the keys it holds.
 *
 * @param menu       the seven menu entries in their fixed order, built or not
 * @param state      the server state when the page was rendered
 * @param devProfile the academy home path when it is not the default home, for the dev banner
 */
record HeaderModel(List<MenuEntry> menu, ServerState state, Optional<String> devProfile) {

    HeaderModel {
        menu = List.copyOf(menu);
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(devProfile, "devProfile");
    }

    /**
     * The path the dev banner names: once for a development profile, none for the default home. A list, so the page
     * shows the banner by iterating over it and holds no condition of its own.
     */
    public List<String> devBanner() {
        return devProfile.stream().toList();
    }

    /**
     * The server as a page sees it (TEST-CONDITION-CONTRACT-02): running when it answers, reconnecting when it answers
     * and the live stream dropped, stopped when it does not answer.
     */
    enum ServerState {
        RUNNING, RECONNECTING, STOPPED;

        /** The value of the page's {@code data-server-state} attribute, which the page script changes later. */
        public String attribute() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
