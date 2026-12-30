package lk.gov.ciaboc.sso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import lk.gov.ciaboc.sso.signout.SignOutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** What a connected application sees: sign-in, the facts in the tokens, and sign-out. */
class OpenIdConnectTest extends SsoTest {

    @Autowired
    SignOutService signOut;

    @Autowired
    TransactionTemplate transaction;

    private JsonNode tokensFor(Browser browser) {
        Browser.Answer answer = browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK,
                browser.codeFor("reception", RECEPTION_CALLBACK));
        assertThat(answer.status()).as(answer.body()).isEqualTo(200);
        return answer.json();
    }

    @Test
    void discoveryDocumentDescribesTheSso() {
        JsonNode provider = browser().get("/.well-known/openid-configuration").json();
        assertThat(provider.path("issuer").asString()).isEqualTo("http://sso.test:9000");
        assertThat(provider.path("authorization_endpoint").asString()).isEqualTo("http://sso.test:9000/oauth2/authorize");
        assertThat(provider.path("end_session_endpoint").asString()).isEqualTo("http://sso.test:9000/connect/logout");
        assertThat(provider.path("backchannel_logout_supported").asBoolean()).isTrue();
        assertThat(provider.path("scopes_supported").toString()).contains("openid", "profile", "email");
    }

    @Test
    void publishedKeysContainNoPrivatePart() {
        JsonNode key = browser().get("/oauth2/jwks").json().path("keys").path(0);
        assertThat(key.path("kty").asString()).isEqualTo("RSA");
        assertThat(key.has("n")).isTrue();
        assertThat(key.has("d") || key.has("p") || key.has("q")).isFalse();
    }

    @Test
    void privateKeyIsNotReadableInTheDatabase() {
        String stored = jdbc.sql("SELECT encrypted_key FROM signing_key").query(String.class).single();
        assertThat(stored).doesNotContain("kty").doesNotContain("\"d\"");
    }

    @Test
    void applicationReceivesRoleAndPermissions() {
        Person person = newPerson("desk", access("reception", "RECEPTIONIST", "vehicles.view"));
        Browser browser = signedIn(person);
        JsonNode tokens = tokensFor(browser);

        Jwt id = jwtDecoder.decode(tokens.path("id_token").asString());
        assertThat(id.getClaimAsString("iss")).isEqualTo("http://sso.test:9000");
        assertThat(id.getAudience()).containsExactly("reception");
        assertThat(id.getSubject()).isEqualTo(person.id());
        assertThat(id.getClaimAsString("nonce")).isEqualTo("nonce-1");
        assertThat(id.getClaimAsString("preferred_username")).isEqualTo(person.username());
        assertThat(id.getClaimAsString("name")).isEqualTo("Person " + person.username());
        assertThat(id.getClaimAsStringList("roles")).containsExactly("RECEPTIONIST");
        assertThat(id.getClaimAsString("role_name")).isEqualTo("Receptionist");
        assertThat(id.getClaimAsStringList("permissions"))
                .containsExactly("visitors.view", "visitors.manage", "visitors.edit", "vehicles.view");
        assertThat(id.getClaimAsString("sid")).isNotBlank().isNotEqualTo(browser.cookie("CIABOC_SSO_SESSION"));
        assertThat(id.getClaimAsInstant("auth_time")).isNotNull();

        Browser.Answer userInfo = browser.send(browser.request("/userinfo")
                .header("Authorization", "Bearer " + tokens.path("access_token").asString()).GET());
        assertThat(userInfo.json().path("sub").asString()).isEqualTo(person.id());
        assertThat(userInfo.json().path("permissions").size()).isEqualTo(4);
        assertThat(userInfo.json().has("sid")).isFalse();
    }

    @Test
    void secondBrowserKeepsItsOwnSessionId() {
        Person person = newPerson("pc", access("reception", "RECEPTIONIST"));
        Browser one = signedIn(person);
        Browser two = signedIn(person);
        String codeOne = one.codeFor("reception", RECEPTION_CALLBACK);
        String codeTwo = two.codeFor("reception", RECEPTION_CALLBACK);
        String sidTwo = jwtDecoder.decode(two.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, codeTwo).json()
                .path("id_token").asString()).getClaimAsString("sid");
        String sidOne = jwtDecoder.decode(one.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, codeOne).json()
                .path("id_token").asString()).getClaimAsString("sid");
        assertThat(sidOne).isNotEqualTo(sidTwo);

        one.post("/api/auth/logout", Map.of());
        assertThat(nextSignOut().getClaimAsString("sid")).as("only the first computer is signed out").isEqualTo(sidOne);
        waitForSignOuts();
        assertThat(receivedSignOuts).isEmpty();
        assertThat(two.get("/api/account").status()).isEqualTo(200);
    }

    @Test
    void notSignedInLeadsToTheLoginPageAndBack() {
        String wanted = Browser.authorizeUrl("reception", RECEPTION_CALLBACK);
        Browser.Answer answer = browser().get(wanted);
        assertThat(answer.status()).isEqualTo(302);
        assertThat(answer.location()).isEqualTo("/login?continue=" + URLEncoder.encode(wanted, StandardCharsets.UTF_8));
    }

    @Test
    void temporaryPasswordIsReplacedBeforeAnApplicationOpens() {
        String username = uniqueName("temp");
        String temporary = admin.post("/api/admin/accounts", Map.of("details", Map.of("username", username, "fullName", "Temp"),
                "access", List.of(access("reception", "RECEPTIONIST")))).json().path("temporaryPassword").asString();
        Browser browser = browser();
        browser.signIn(username, temporary);
        assertThat(browser.get(Browser.authorizeUrl("reception", RECEPTION_CALLBACK)).location())
                .startsWith("/change-password?continue=%2Foauth2%2Fauthorize%3F");
    }

    @Test
    void withoutAccessTheApplicationDoesNotOpen() {
        Person person = newPerson("none");
        assertThat(signedIn(person).get(Browser.authorizeUrl("reception", RECEPTION_CALLBACK)).location())
                .isEqualTo("/no-access?app=reception");
        assertThat(jdbc.sql("SELECT detail FROM audit_event WHERE action = 'APPLICATION_DENIED' AND account_id = CAST(:id AS uuid)")
                .param("id", person.id()).query(String.class).single()).isEqualTo("No access was given");
    }

    @Test
    void accessTakenAwayBetweenSignInAndTokenStopsTheSignIn() {
        Person person = newPerson("late", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        String code = browser.codeFor("reception", RECEPTION_CALLBACK);
        admin.put("/api/admin/accounts/" + person.id() + "/access", Map.of("access", List.of()));
        Browser.Answer answer = browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, code);
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().path("error").asString()).isEqualTo("invalid_grant");
    }

    @Test
    void passwordResetStopsASignInThatIsHalfWay() {
        Person person = newPerson("half", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        String code = browser.codeFor("reception", RECEPTION_CALLBACK);
        assertThat(admin.post("/api/admin/accounts/" + person.id() + "/reset-password", Map.of()).status()).isEqualTo(200);
        Browser.Answer answer = browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, code);
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().path("error").asString()).isEqualTo("invalid_grant");
    }

    /** Both at the same moment: otherwise the application would keep a session with the old role. */
    @Test
    void changedAccessAlsoEndsASignInThatIsJustBeingRecorded() throws Exception {
        Person person = newPerson("race", access("reception", "RECEPTIONIST"));
        Map<String, Object> newAccess = Map.of("access", List.of(access("reception", "VEHICLE_MANAGER")));
        CompletableFuture<Integer> change = transaction.execute(status -> {
            signOut.beginSignIn();
            jdbc.sql("""
                            INSERT INTO application_session (sid, application_id, account_id, signed_in_at)
                            SELECT 'race', id, CAST(:account AS uuid), now() FROM application WHERE client_id = 'reception'
                            """).param("account", person.id()).update();
            CompletableFuture<Integer> request = CompletableFuture.supplyAsync(
                    () -> admin.put("/api/admin/accounts/" + person.id() + "/access", newAccess).status());
            assertThatThrownBy(() -> request.get(600, TimeUnit.MILLISECONDS)).as("waits").isInstanceOf(TimeoutException.class);
            return request;
        });
        assertThat(change.get(8, TimeUnit.SECONDS)).isEqualTo(200);
        assertThat(nextSignOut().getSubject()).isEqualTo(person.id());
    }

    @Test
    void lastOpenedIsStillKnownAfterSigningOut() {
        Person person = newPerson("again", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        assertThat(browser.get("/api/portal/applications").json().get(0).path("lastOpenedAt").isNull()).isTrue();
        tokensFor(browser);
        browser.post("/api/auth/logout", Map.of());
        assertThat(signedIn(person).get("/api/portal/applications").json().get(0).path("lastOpenedAt").isNull()).isFalse();
        for (JsonNode one : admin.get("/api/admin/applications/" + application("reception").path("id").asString() + "/people").json()) {
            if (one.path("username").asString().equals(person.username())) {
                assertThat(one.path("lastOpenedAt").isNull()).isFalse();
            }
        }
    }

    @Test
    void codeWorksOnceAndOnlyWithSecretAndVerifier() {
        Person person = newPerson("code", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        String code = browser.codeFor("reception", RECEPTION_CALLBACK);
        assertThat(browser.exchange("reception", "wrong-secret", RECEPTION_CALLBACK, code).status()).isEqualTo(401);
        assertThat(browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, code).status()).isEqualTo(200);
        assertThat(browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK, code).status()).isEqualTo(400);
        // PKCE is not optional
        String withoutChallenge = Browser.authorizeUrl("reception", RECEPTION_CALLBACK).replaceAll("&?code_challenge(_method)?=[^&]*", "");
        assertThat(withoutChallenge).doesNotContain("challenge");
        assertThat(browser.get(withoutChallenge).location()).contains("error=invalid_request");
    }

    @Test
    void unknownRedirectAddressIsRefused() {
        Browser browser = signedIn(newPerson("redirect", access("reception", "RECEPTIONIST")));
        Browser.Answer answer = browser.get(Browser.authorizeUrl("reception", "http://evil.test/callback"));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.location()).isNull();
        assertThat(browser.get(Browser.authorizeUrl("reception", "http://192.168.1.50:5173/api/auth/callback/sso")).location())
                .as("the second configured address works").startsWith("http://192.168.1.50:5173/api/auth/callback/sso?code=");
    }

    @Test
    void signOutInTheApplicationEndsTheSsoSession() {
        Person person = newPerson("rp", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        String idToken = tokensFor(browser).path("id_token").asString();
        Browser.Answer answer = browser.get("/connect/logout?" + Browser.form(Map.of("id_token_hint", idToken,
                "post_logout_redirect_uri", "http://reception.test:5173/login", "state", "signed-out")));
        assertThat(answer.location()).isEqualTo("http://reception.test:5173/login?state=signed-out");
        assertThat(browser.get("/api/account").status()).isEqualTo(401);

        Jwt told = nextSignOut();
        assertThat(told.getHeaders().get("typ")).isEqualTo("logout+jwt");
        assertThat(told.getAudience()).containsExactly("reception");
        assertThat(told.getSubject()).isEqualTo(person.id());
        assertThat(told.getClaimAsString("sid")).isEqualTo(jwtDecoder.decode(idToken).getClaimAsString("sid"));
        assertThat(told.getClaimAsMap("events")).containsKey("http://schemas.openid.net/event/backchannel-logout");
        assertThat(told.getClaims()).doesNotContainKey("nonce").containsKey("jti");
    }

    /** A link on another web site must not be able to sign anybody out. */
    @Test
    void signOutWithoutAValidTokenAsksThePerson() {
        Browser browser = signedIn(newPerson("csrf", access("reception", "RECEPTIONIST")));
        assertThat(browser.get("/connect/logout?id_token_hint=not-a-token").location()).isEqualTo("/signed-out");
        assertThat(browser.get("/api/account").status()).isEqualTo(200);
    }

    @Test
    void signOutNeverRedirectsToAnUnknownAddress() {
        Browser browser = signedIn(newPerson("open", access("reception", "RECEPTIONIST")));
        String idToken = tokensFor(browser).path("id_token").asString();
        Browser.Answer answer = browser.get("/connect/logout?" + Browser.form(Map.of("id_token_hint", idToken,
                "post_logout_redirect_uri", "http://evil.test/")));
        assertThat(answer.location()).isEqualTo("/signed-out");
    }

    @Test
    void undeliveredSignOutIsRetriedAndShownToAdministrators() {
        Browser browser = signedIn(newPerson("retry", access("reception", "RECEPTIONIST")));
        tokensFor(browser);
        applicationAnswer.set(500);
        browser.post("/api/auth/logout", Map.of());
        Jwt first = nextSignOut();
        String details = "/api/admin/applications/" + application("reception").path("id").asString();
        assertThat(first).isNotNull();
        waitUntil(() -> admin.get(details).json().path("signOutError").asString("").contains("500"));

        applicationAnswer.set(200);
        jdbc.sql("UPDATE sign_out_notice SET next_attempt_at = now()").update();
        nextSignOut();
        waitForSignOuts();
        assertThat(admin.get(details).json().path("signOutError").isNull()).isTrue();
    }

    private static void waitUntil(BooleanSupplier condition) {
        for (int i = 0; i < 80; i++) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException ex) {
                throw new IllegalStateException(ex);
            }
        }
        throw new AssertionError("Did not happen within 4 seconds");
    }
}
