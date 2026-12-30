package lk.gov.ciaboc.sso;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Signing in to the SSO itself: passwords, lockout, sessions. */
class SignInTest extends SsoTest {

    @Test
    void unknownUserAndWrongPasswordGetTheSameAnswer() {
        Person person = newPerson("same");
        Browser.Answer unknown = browser().signIn("nobody-here", "Wrong-pass-1");
        Browser.Answer wrong = browser().signIn(person.username(), "Wrong-pass-1");
        assertThat(unknown.status()).isEqualTo(401);
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(wrong.body()).isEqualTo(unknown.body());
    }

    @Test
    void usernameIsNotCaseSensitive() {
        Person person = newPerson("case");
        assertThat(browser().signIn(person.username().toUpperCase(), person.password()).status()).isEqualTo(200);
    }

    @Test
    void temporaryPasswordMustBeReplacedBeforeAnythingElse() {
        String username = uniqueName("first");
        Browser.Answer created = admin.post("/api/admin/accounts", Map.of("details",
                Map.of("username", username, "fullName", "New Person"), "access", List.of(access("sso", "ADMINISTRATOR"))));
        String temporary = created.json().path("temporaryPassword").asString();
        Browser person = browser();

        assertThat(person.signIn(username, temporary).json().path("account").path("mustChangePassword").asBoolean()).isTrue();
        assertThat(person.get("/api/portal/applications").status()).isEqualTo(403);
        assertThat(person.get("/api/admin/accounts").status()).isEqualTo(403);

        assertThat(person.post("/api/account/password", Map.of("newPassword", "short1")).json().path("fields").path("newPassword").asString())
                .contains("at least 10");
        assertThat(person.post("/api/account/password", Map.of("newPassword", username + "-2026x")).status()).isEqualTo(400);
        assertThat(person.post("/api/account/password", Map.of("newPassword", "onlyletters")).status()).isEqualTo(400);
        assertThat(person.post("/api/account/password", Map.of("newPassword", temporary)).status()).isEqualTo(400);
        assertThat(person.post("/api/account/password", Map.of("newPassword", "Good-choice-42")).status()).isEqualTo(204);

        assertThat(person.get("/api/admin/accounts").status()).as("same session goes on").isEqualTo(200);
        assertThat(browser().signIn(username, temporary).status()).as("temporary password is used up").isEqualTo(401);
    }

    @Test
    void fiveWrongPasswordsLockTheAccountUntilItIsUnlocked() {
        Person person = newPerson("lock");
        for (int i = 0; i < 5; i++) {
            assertThat(browser().signIn(person.username(), "Wrong-pass-" + i).status()).isEqualTo(401);
        }
        assertThat(browser().signIn(person.username(), person.password()).status()).as("right password, but locked").isEqualTo(401);
        assertThat(admin.get("/api/admin/accounts/" + person.id()).json().path("locked").asBoolean()).isTrue();

        assertThat(admin.post("/api/admin/accounts/" + person.id() + "/unlock", Map.of()).status()).isEqualTo(200);
        assertThat(browser().signIn(person.username(), person.password()).status()).isEqualTo(200);
    }

    @Test
    void lockEndsByItself() {
        Person person = newPerson("wait");
        for (int i = 0; i < 5; i++) {
            browser().signIn(person.username(), "Wrong-pass-" + i);
        }
        jdbc.sql("UPDATE account SET locked_until = now() - interval '1 second' WHERE username = :name")
                .param("name", person.username()).update();
        assertThat(browser().signIn(person.username(), "Wrong-again-1").status()).isEqualTo(401);
        assertThat(jdbc.sql("SELECT failed_sign_ins FROM account WHERE username = :name").param("name", person.username())
                .query(Integer.class).single()).as("counting starts again").isEqualTo(1);
        assertThat(browser().signIn(person.username(), person.password()).status()).isEqualTo(200);
    }

    /** Guesses sent all at once must not each see "not locked yet". */
    @Test
    void guessesInParallelAreCountedToo() throws Exception {
        Person person = newPerson("race");
        try (ExecutorService executor = Executors.newFixedThreadPool(12)) {
            List<Callable<Integer>> guesses = IntStream.range(0, 24)
                    .mapToObj(i -> (Callable<Integer>) () -> browser().signIn(person.username(), "Guess-number-" + i).status()).toList();
            for (Future<Integer> guess : executor.invokeAll(guesses)) {
                assertThat(guess.get()).isIn(401, 429);
            }
        }
        long checked = jdbc.sql("SELECT count(*) FROM audit_event WHERE account_name = :name AND detail = 'Wrong password'")
                .param("name", "Person " + person.username()).query(Long.class).single();
        assertThat(checked).as("passwords really compared").isLessThanOrEqualTo(5);
        assertThat(browser().signIn(person.username(), person.password()).status()).isNotEqualTo(200);
    }

    @Test
    void switchingAnAccountOffEndsItsSessionAtOnce() {
        Person person = newPerson("off");
        Browser browser = signedIn(person);
        assertThat(browser.get("/api/portal/applications").status()).isEqualTo(200);

        admin.post("/api/admin/accounts/" + person.id() + "/status", Map.of("enabled", false));

        assertThat(browser.get("/api/portal/applications").status()).isEqualTo(401);
        assertThat(browser().signIn(person.username(), person.password()).message()).contains("switched off");
    }

    @Test
    void changingThePasswordEndsOtherSessionsButNotThisOne() {
        Person person = newPerson("two");
        Browser here = signedIn(person);
        Browser elsewhere = signedIn(person);
        assertThat(here.post("/api/account/password", Map.of("currentPassword", "Not-my-pass-1", "newPassword", "Another-one-88")).json()
                .path("fields").has("currentPassword")).isTrue();

        assertThat(here.post("/api/account/password",
                Map.of("currentPassword", person.password(), "newPassword", "Another-one-88")).status()).isEqualTo(204);

        assertThat(here.get("/api/account").status()).isEqualTo(200);
        assertThat(elsewhere.get("/api/account").status()).isEqualTo(401);
    }

    /** The pages load several things at once, and applications know the session by its id. */
    @Test
    void sessionKeepsItsIdWhileThePagesAreUsed() throws Exception {
        Browser browser = signedIn(newPerson("together"));
        String id = browser.cookie("CIABOC_SSO_SESSION");
        Callable<Integer> load = () -> browser.get("/api/portal/applications").status();
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            for (Future<Integer> status : threads.invokeAll(Collections.nCopies(16, load))) {
                assertThat(status.get()).isEqualTo(200);
            }
        }
        assertThat(browser.cookie("CIABOC_SSO_SESSION")).isEqualTo(id);
    }

    @Test
    void signInGivesANewSessionId() {
        Person person = newPerson("fix");
        Browser browser = signedIn(person);
        String before = browser.cookie("CIABOC_SSO_SESSION");
        browser.signIn(person.username(), person.password());
        assertThat(browser.cookie("CIABOC_SSO_SESSION")).isNotEqualTo(before);
    }

    @Test
    void requestsWithoutTheCsrfHeaderAreRefused() {
        Browser browser = browser();
        browser.get("/api/auth/csrf");
        String token = browser.cookie("SSO-XSRF-TOKEN");
        assertThat(browser.send(browser.request("/api/auth/logout").POST(HttpRequest.BodyPublishers.noBody())).status()).isEqualTo(403);
        // A form on another port of the same host can read the cookie but cannot set a header.
        assertThat(browser.send(browser.request("/api/auth/logout").header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("_csrf=" + token))).status()).isEqualTo(403);
        assertThat(browser.post("/api/auth/logout", Map.of()).status()).isEqualTo(204);
    }

    @Test
    void sessionCookieIsHiddenFromScripts() {
        Person person = newPerson("cookie");
        Browser browser = browser();
        List<String> cookies = browser.signIn(person.username(), person.password()).headers().allValues("Set-Cookie");
        assertThat(cookies).anySatisfy(cookie -> assertThat(cookie).startsWith("CIABOC_SSO_SESSION=").contains("HttpOnly").contains("SameSite=Lax"));
    }
}
