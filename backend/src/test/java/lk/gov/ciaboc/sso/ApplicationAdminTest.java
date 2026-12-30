package lk.gov.ciaboc.sso;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import tools.jackson.databind.JsonNode;

/** Connecting further applications, and defining what can be done inside them. */
class ApplicationAdminTest extends SsoTest {

    private static final String CALLBACK = "https://payroll.test/login/callback";

    private Map<String, Object> form(String clientId) {
        return new HashMap<>(Map.of("clientId", clientId, "clientType", "WEB", "name", "Payroll " + clientId, "icon", "wallet",
                "launchUrl", "https://payroll.test/login", "redirectUris", List.of(CALLBACK), "signOutUris", List.of("https://payroll.test/"),
                "backchannelLogoutUrl", applicationAddress() + "/payroll-logout"));
    }

    private String path(JsonNode created) {
        return "/api/admin/applications/" + created.path("id").asString();
    }

    /** From nothing to a working sign-in, the way an administrator would connect the next application. */
    @Test
    void newApplicationCanBeUsedStraightAway() {
        String clientId = uniqueName("payroll");
        JsonNode created = admin.post("/api/admin/applications", form(clientId)).json();
        String secret = created.path("clientSecret").asString();
        assertThat(secret).hasSizeGreaterThan(40);
        assertThat(jdbc.sql("SELECT client_secret_hash FROM application WHERE client_id = :id").param("id", clientId)
                .query(String.class).single()).startsWith("{bcrypt}").doesNotContain(secret);

        admin.post(path(created) + "/permissions", Map.of("code", "salaries.view", "name", "View salaries"));
        String permission = idOf(application(clientId).path("permissions"), "salaries.view");
        admin.post(path(created) + "/roles", Map.of("code", "CLERK", "name", "Clerk", "permissionIds", List.of(permission)));

        Person person = newPerson("clerk", access(clientId, "CLERK"));
        Browser browser = signedIn(person);
        Jwt token = jwtDecoder.decode(browser.exchange(clientId, secret, CALLBACK, browser.codeFor(clientId, CALLBACK)).json()
                .path("id_token").asString());
        assertThat(token.getAudience()).containsExactly(clientId);
        assertThat(token.getClaimAsStringList("permissions")).containsExactly("salaries.view");
        assertThat(browser.get(Browser.authorizeUrl("reception", RECEPTION_CALLBACK)).location())
                .as("access to one application is not access to another").isEqualTo("/no-access?app=reception");
    }

    @Test
    void publicApplicationSignsInWithoutASecret() {
        String clientId = uniqueName("mobile");
        Map<String, Object> form = form(clientId);
        form.put("clientType", "PUBLIC");
        JsonNode created = admin.post("/api/admin/applications", form).json();
        assertThat(created.path("clientSecret").isNull()).isTrue();
        Browser browser = signedIn(newPerson("phone", access(clientId, "USER")));
        String code = browser.codeFor(clientId, CALLBACK);
        Browser.Answer tokens = browser.send(browser.request("/oauth2/token").header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(Browser.form(Map.of("grant_type", "authorization_code", "code", code,
                        "redirect_uri", CALLBACK, "client_id", clientId, "code_verifier", Browser.VERIFIER)))));
        assertThat(tokens.status()).as(tokens.body()).isEqualTo(200);
        assertThat(tokens.json().has("id_token")).isTrue();
    }

    @Test
    void addressesMustBeCompleteWebAddresses() {
        for (String bad : List.of("javascript:alert(1)", "payroll.test/callback", "https://payroll.test/#x", "ftp://payroll.test/", "https://a:b@payroll.test/")) {
            Map<String, Object> form = form(uniqueName("bad"));
            form.put("launchUrl", bad);
            Browser.Answer answer = admin.post("/api/admin/applications", form);
            assertThat(answer.status()).as(bad).isEqualTo(400);
            assertThat(answer.json().path("fields").has("launchUrl")).as(bad).isTrue();
        }
        Map<String, Object> none = form(uniqueName("none"));
        none.put("redirectUris", List.of(" "));
        assertThat(admin.post("/api/admin/applications", none).json().path("fields").has("redirectUris")).isTrue();
    }

    @Test
    void newSecretReplacesTheOldOne() {
        String clientId = uniqueName("rotate");
        JsonNode created = admin.post("/api/admin/applications", form(clientId)).json();
        String secret = admin.post(path(created) + "/secret", Map.of()).json().path("clientSecret").asString();
        Browser browser = signedIn(newPerson("rotator", access(clientId, "USER")));
        String code = browser.codeFor(clientId, CALLBACK);
        assertThat(browser.exchange(clientId, created.path("clientSecret").asString(), CALLBACK, code).status()).isEqualTo(401);
        assertThat(browser.exchange(clientId, secret, CALLBACK, code).status()).isEqualTo(200);
    }

    @Test
    void changedRoleReachesEverybodyWhoHasIt() {
        String clientId = uniqueName("role");
        JsonNode created = admin.post("/api/admin/applications", form(clientId)).json();
        String secret = created.path("clientSecret").asString();
        admin.post(path(created) + "/permissions", Map.of("code", "reports.view", "name", "View reports"));
        String permission = idOf(application(clientId).path("permissions"), "reports.view");
        String role = idOf(application(clientId).path("roles"), "USER");
        Person person = newPerson("holder", access(clientId, "USER"));
        Browser browser = signedIn(person);
        browser.exchange(clientId, secret, CALLBACK, browser.codeFor(clientId, CALLBACK));

        assertThat(admin.put(path(created) + "/roles/" + role,
                Map.of("code", "USER", "name", "Reader", "permissionIds", List.of(permission))).status()).isEqualTo(200);

        assertThat(nextSignOut().getSubject()).isEqualTo(person.id());
        Jwt token = jwtDecoder.decode(browser.exchange(clientId, secret, CALLBACK, browser.codeFor(clientId, CALLBACK)).json()
                .path("id_token").asString());
        assertThat(token.getClaimAsStringList("permissions")).containsExactly("reports.view");
        assertThat(token.getClaimAsString("role_name")).isEqualTo("Reader");
    }

    @Test
    void whatIsInUseCannotBeDeleted() {
        String clientId = uniqueName("used");
        JsonNode created = admin.post("/api/admin/applications", form(clientId)).json();
        admin.post(path(created) + "/permissions", Map.of("code", "things.view", "name", "View things"));
        String permission = idOf(application(clientId).path("permissions"), "things.view");
        admin.post(path(created) + "/roles", Map.of("code", "VIEWER", "name", "Viewer", "permissionIds", List.of(permission)));
        String role = idOf(application(clientId).path("roles"), "VIEWER");
        Person person = newPerson("user", access(clientId, "VIEWER"));

        assertThat(admin.delete(path(created) + "/permissions/" + permission).message()).contains("Viewer");
        assertThat(admin.delete(path(created) + "/roles/" + role).message()).contains("1 person has this role");
        assertThat(admin.delete(path(created)).status()).isEqualTo(409);

        admin.put("/api/admin/accounts/" + person.id() + "/access", Map.of("access", List.of()));
        assertThat(admin.delete(path(created) + "/roles/" + role).status()).isEqualTo(200);
        assertThat(admin.delete(path(created) + "/permissions/" + permission).status()).isEqualTo(200);
        assertThat(admin.delete(path(created)).status()).isEqualTo(204);
    }

    @Test
    void switchedOffApplicationDoesNotOpenAndSignsItsPeopleOut() {
        String clientId = uniqueName("closed");
        JsonNode created = admin.post("/api/admin/applications", form(clientId)).json();
        Person person = newPerson("guest", access(clientId, "USER"));
        Browser browser = signedIn(person);
        browser.exchange(clientId, created.path("clientSecret").asString(), CALLBACK, browser.codeFor(clientId, CALLBACK));

        admin.post(path(created) + "/status", Map.of("enabled", false));

        assertThat(nextSignOut().getSubject()).isEqualTo(person.id());
        assertThat(browser.get(Browser.authorizeUrl(clientId, CALLBACK)).location()).isEqualTo("/no-access?app=" + clientId);
        assertThat(browser.get("/api/portal/applications").body()).doesNotContain(clientId);
    }

    @Test
    void theSsoItselfIsProtected() {
        String sso = "/api/admin/applications/" + application("sso").path("id").asString();
        assertThat(admin.post(sso + "/status", Map.of("enabled", false)).status()).isEqualTo(409);
        assertThat(admin.delete(sso).status()).isEqualTo(409);
        String administrator = idOf(application("sso").path("roles"), "ADMINISTRATOR");
        assertThat(admin.put(sso + "/roles/" + administrator, Map.of("code", "ADMINISTRATOR", "name", "X", "permissionIds", List.of()))
                .message()).contains("fixed");
        assertThat(browser().get(Browser.authorizeUrl("sso", CALLBACK)).status()).isEqualTo(400);

        // Somebody who may connect applications still may not widen the SSO's own roles.
        String manage = idOf(application("sso").path("permissions"), "applications.manage");
        admin.post(sso + "/roles", Map.of("code", uniqueName("INTEGRATOR"), "name", "Integrator", "permissionIds", List.of(manage)));
        JsonNode roles = application("sso").path("roles");
        String code = roles.path(roles.size() - 1).path("code").asString();
        Browser integrator = signedIn(newPerson("integrator", access("sso", code)));
        assertThat(integrator.get("/api/admin/applications").status()).isEqualTo(200);
        assertThat(integrator.post(sso + "/roles", Map.of("code", "SNEAKY", "name", "Sneaky", "permissionIds", List.of())).status()).isEqualTo(403);
    }

    @Test
    void receptionWasConnectedWithItsThreeRoles() {
        JsonNode reception = application("reception");
        assertThat(reception.path("roles").valueStream().map(role -> role.path("code").asString()))
                .containsExactly("ADMIN", "RECEPTIONIST", "VEHICLE_MANAGER");
        JsonNode details = admin.get("/api/admin/applications/" + reception.path("id").asString()).json();
        assertThat(details.path("redirectUris").toString()).contains(RECEPTION_CALLBACK, "http://192.168.1.50:5173/api/auth/callback/sso");
        assertThat(details.path("backchannelLogoutUrl").asString()).isEqualTo(applicationAddress() + "/api/auth/backchannel-logout");
        assertThat(details.toString()).doesNotContain("bcrypt").doesNotContain(RECEPTION_SECRET);
    }
}
