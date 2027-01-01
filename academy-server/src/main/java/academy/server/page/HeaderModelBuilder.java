package academy.server.page;

import academy.server.page.HeaderModel.ServerState;
import academy.server.page.MenuEntry.Page;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Builds the header of a page from the page shown and the progress answer's dev profile. */
final class HeaderModelBuilder {

    private HeaderModelBuilder() {
    }

    /** The header for the page {@code shown}; the server renders it, so its state is running. */
    static HeaderModel build(Page shown, Optional<String> devProfile) {
        List<MenuEntry> menu = Arrays.stream(Page.values()).map(page -> page.entry(shown)).toList();
        return new HeaderModel(menu, ServerState.RUNNING, devProfile);
    }
}
