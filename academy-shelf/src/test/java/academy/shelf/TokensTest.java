package academy.shelf;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Shelf tokens: who may sign in, whom a token names, and how long it lives (Shelf API, Authentication). */
class TokensTest {

    static final User READER = Tokens.signIn("reader", "reader-pass").orElseThrow();
    static final User READER2 = Tokens.signIn("reader2", "reader2-pass").orElseThrow();
    static final User ADMIN = Tokens.signIn("admin", "admin-pass").orElseThrow();

    @Test
    void signsInOnlyTheThreeSeedUsersWithTheirOwnPassword() {
        assertThat(Tokens.signIn("reader", "reader-pass")).map(User::role).contains(Role.READER);
        assertThat(Tokens.signIn("reader2", "reader2-pass")).map(User::role).contains(Role.READER);
        assertThat(Tokens.signIn("admin", "admin-pass")).map(User::role).contains(Role.ADMIN);
        assertThat(Tokens.signIn("admin", "reader-pass")).isEmpty();
        assertThat(Tokens.signIn("Admin", "admin-pass")).isEmpty();
        assertThat(Tokens.signIn("nobody", "x")).isEmpty();
        assertThat(Tokens.signIn(null, null)).isEmpty();
    }

    @Test
    void theReadersTokenNamesTheReader() {
        Tokens tokens = new Tokens(new MovableClock());
        String reader = tokens.issue(READER);
        tokens.issue(READER2);

        Optional<User> user = tokens.userOf(reader);

        assertThat(user).as("the user of the reader's token after reader2 got a token").contains(READER);
    }

    @Test
    void reader2sTokenNamesReader2() {
        Tokens tokens = new Tokens(new MovableClock());
        tokens.issue(READER);
        String reader2 = tokens.issue(READER2);

        Optional<User> user = tokens.userOf(reader2);

        assertThat(user).as("the user of reader2's token after the reader got a token").contains(READER2);
    }

    @Test
    void aTokenIsValidRightAfterItIsIssued() {
        Tokens tokens = new Tokens(new MovableClock());
        String token = tokens.issue(ADMIN);

        Optional<User> user = tokens.userOf(token);

        assertThat(user).as("the user of a token just issued").contains(ADMIN);
    }

    @Test
    void aTokenIsStillValidAfter3599Seconds() {
        MovableClock clock = new MovableClock();
        Tokens tokens = new Tokens(clock);
        String token = tokens.issue(ADMIN);
        clock.now = clock.now.plus(Duration.ofSeconds(3599));

        Optional<User> user = tokens.userOf(token);

        assertThat(user).as("the user of a token 3599 seconds old").contains(ADMIN);
    }

    @Test
    void aTokenExpiresAfter3600Seconds() {
        MovableClock clock = new MovableClock();
        Tokens tokens = new Tokens(clock);
        String token = tokens.issue(ADMIN);
        clock.now = clock.now.plus(Duration.ofSeconds(3600));

        Optional<User> user = tokens.userOf(token);

        assertThat(user).as("the user of a token 3600 seconds old, which expired after expiresIn").isEmpty();
    }

    @Test
    void aTokenThatWasNeverIssuedHasNoUser() {
        Tokens tokens = new Tokens(new MovableClock());

        Optional<User> user = tokens.userOf("not-issued");

        assertThat(user).as("the user of a token that was never issued").isEmpty();
    }

    @Test
    void aMissingTokenHasNoUser() {
        Tokens tokens = new Tokens(new MovableClock());

        Optional<User> user = tokens.userOf(null);

        assertThat(user).as("the user of a missing token").isEmpty();
    }

    @Test
    void everyIssuedTokenIsNew() {
        Tokens tokens = new Tokens(new MovableClock());

        String first = tokens.issue(READER);
        String second = tokens.issue(READER);

        assertThat(second).as("a second token for the same user, compared with the first").isNotEqualTo(first);
    }
}
