package academy.server.page;

import java.util.Objects;

/**
 * One entry of the menu in the header (TEST-CONDITION-CONTRACT-01). It never holds a word: {@code words} is the key
 * of its words in messages.properties.
 *
 * @param words   the key of the entry's words in messages.properties
 * @param address the address of the entry's page
 * @param built   whether the page exists; a page that does not is never linked
 * @param shown   whether it is the page the learner is on
 */
record MenuEntry(String words, String address, boolean built, boolean shown) {

    MenuEntry {
        Objects.requireNonNull(words, "words");
        Objects.requireNonNull(address, "address");
    }

    /** The pages of the menu, in the fixed order of the screen contract. */
    enum Page {
        TODAY("menu.today", "/today", true),
        LESSONS("menu.lessons", "/lessons", true),
        RESULTS("menu.results", "/results", true),
        GUIDES("menu.guides", "/guides", false),
        SKILL_CARD("menu.skill-card", "/skill-card", false),
        HELP("menu.help", "/help", false),
        ABOUT("menu.about", "/about", false);

        private final String words;
        private final String address;
        private final boolean built;

        Page(String words, String address, boolean built) {
            this.words = words;
            this.address = address;
            this.built = built;
        }

        /** This page's menu entry, marked when it is the page {@code shown}. */
        MenuEntry entry(Page shown) {
            return new MenuEntry(words, address, built, this == shown);
        }
    }
}
