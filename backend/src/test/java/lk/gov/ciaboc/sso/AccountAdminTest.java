package lk.gov.ciaboc.sso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Creating accounts, deciding what each person can open, and who is allowed to decide it. */
class AccountAdminTest extends SsoTest {

    @SafeVarargs
    private Browser.Answer create(Browser by, String username, Map<String, Object>... access) {
        return by.post("/api/admin/accounts", Map.of("details", Map.of("username", username, "fullName", "Person " + username),
                "access", List.of(access)));
    }

    @SafeVarargs
    private Browser.Answer changeAccess(Browser by, String accountId, Map<String, Object>... access) {
        return by.put("/api/admin/accounts/" + accountId + "/access", Map.of("access", List.of(access)));
    }

    /** Opens the reception application as this person, so that there is a session to end. */
    private void openReception(Browser browser) {
        assertThat(browser.exchange("reception", RECEPTION_SECRET, RECEPTION_CALLBACK,
                browser.codeFor("reception", RECEPTION_CALLBACK)).status()).isEqualTo(200);
    }

    @Test
    void newAccountHasRoleAndExtraPermissionInTheChosenApplication() {
        String username = uniqueName("new");
        JsonNode created = create(admin, username, access("reception", "VEHICLE_MANAGER", "visitors.view", "vehicles.view")).json();
        assertThat(created.path("temporaryPassword").asString()).matches("[A-Za-z0-9]{4}-[A-Za-z0-9]{4}-[A-Za-z0-9]{4}");

        JsonNode access = admin.get("/api/admin/accounts/" + created.path("id").asString()).json().path("access");
        assertThat(access.size()).isEqualTo(1);
        assertThat(access.path(0).path("roleName").asString()).isEqualTo("Vehicle Manager");
        assertThat(access.path(0).path("extraPermissionIds").size()).as("vehicles.view is already part of the role").isEqualTo(1);
    }

    @Test
    void usernameAndEmailAreUniqueWhateverTheirCase() {
        String username = uniqueName("Unique");
        Map<String, Object> details = Map.of("username", username, "fullName", "One", "email", username + "@ciaboc.test");
        assertThat(admin.post("/api/admin/accounts", Map.of("details", details, "access", List.of())).status()).isEqualTo(201);

        assertThat(create(admin, username.toLowerCase()).json().path("fields").has("username")).isTrue();
        Browser.Answer sameEmail = admin.post("/api/admin/accounts", Map.of("details", Map.of("username", uniqueName("other"),
                "fullName", "Two", "email", username.toUpperCase() + "@CIABOC.test"), "access", List.of()));
        assertThat(sameEmail.status()).isEqualTo(400);
        assertThat(sameEmail.json().path("fields").has("email")).isTrue();
    }

    @Test
    void invalidInputIsExplainedPerField() {
        Browser.Answer answer = admin.post("/api/admin/accounts",
                Map.of("details", Map.of("username", "a b", "fullName", " ", "email", "no"), "access", List.of()));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().path("fields").propertyNames()).contains("details.username", "details.fullName", "details.email");
        assertThat(answer.message()).isNotBlank();
    }

    @Test
    void changedAccessSignsThePersonOutOfThatApplicationOnly() {
        Person person = newPerson("change", access("reception", "RECEPTIONIST"));
        Browser browser = signedIn(person);
        openReception(browser);

        assertThat(changeAccess(admin, person.id(), access("reception", "ADMIN")).status()).isEqualTo(200);

        assertThat(nextSignOut().getSubject()).isEqualTo(person.id());
        assertThat(browser.get("/api/portal/applications").json().path(0).path("roleName").asString()).isEqualTo("Administrator");
        openReception(browser);     // still signed in to the SSO, so reception opens again without a password
    }

    @Test
    void savingTheSameAccessAgainChangesNothing() {
        Person person = newPerson("same", access("reception", "RECEPTIONIST", "vehicles.view"));
        openReception(signedIn(person));
        assertThat(changeAccess(admin, person.id(), access("reception", "RECEPTIONIST", "vehicles.view")).status()).isEqualTo(200);
        waitForSignOuts();
        assertThat(receivedSignOuts).isEmpty();
    }

    @Test
    void switchingOffResettingAndSigningOutReachTheApplications() {
        for (String action : List.of("status", "reset-password", "sign-out")) {
            Person person = newPerson("reach", access("reception", "RECEPTIONIST"));
            Browser browser = signedIn(person);
            openReception(browser);
            assertThat(admin.post("/api/admin/accounts/" + person.id() + "/" + action, Map.of("enabled", false)).status())
                    .as(action).isIn(200, 204);
            assertThat(nextSignOut().getSubject()).as(action).isEqualTo(person.id());
            assertThat(browser.get("/api/account").status()).as(action).isEqualTo(401);
        }
    }

    @Test
    void peopleWithoutSsoPermissionsCannotReachTheAdminPages() {
        Browser browser = signedIn(newPerson("plain", access("reception", "ADMIN")));
        for (String path : List.of("accounts", "overview", "catalog", "applications", "audit")) {
            assertThat(browser.get("/api/admin/" + path).status()).as(path).isEqualTo(403);
        }
        assertThat(create(browser, uniqueName("x")).status()).isEqualTo(403);
        assertThat(browser().get("/api/admin/accounts").status()).isEqualTo(401);
    }

    @Test
    void accountManagerManagesPeopleButNotAdministrators() {
        Browser manager = signedIn(newPerson("manager", access("sso", "ACCOUNT_MANAGER")));
        String created = create(manager, uniqueName("bymanager"), access("reception", "RECEPTIONIST")).json().path("id").asString();
        assertThat(changeAccess(manager, created, access("reception", "ADMIN")).status()).isEqualTo(200);

        // no way up: neither for others, nor for themselves, nor by taking over an administrator's account
        assertThat(create(manager, uniqueName("up"), access("sso", "ADMINISTRATOR")).status()).isEqualTo(403);
        assertThat(changeAccess(manager, created, access("sso", "AUDITOR")).status()).isEqualTo(403);
        String adminId = admin.get("/api/admin/accounts?search=admin").json().path("accounts").path(0).path("id").asString();
        for (String action : List.of("reset-password", "status", "sign-out", "unlock")) {
            assertThat(manager.post("/api/admin/accounts/" + adminId + "/" + action, Map.of("enabled", false)).status())
                    .as(action).isEqualTo(403);
        }
        assertThat(manager.put("/api/admin/accounts/" + adminId, Map.of("username", "admin", "fullName", "Changed")).status()).isEqualTo(403);
        assertThat(manager.get("/api/admin/applications").status()).isEqualTo(403);
        assertThat(manager.get("/api/admin/audit").status()).isEqualTo(403);
    }

    @Test
    void auditorOnlyLooks() {
        Browser auditor = signedIn(newPerson("auditor", access("sso", "AUDITOR")));
        assertThat(auditor.get("/api/admin/audit").status()).isEqualTo(200);
        assertThat(auditor.get("/api/admin/accounts").status()).isEqualTo(200);
        assertThat(create(auditor, uniqueName("no")).status()).isEqualTo(403);
        assertThat(auditor.delete("/api/admin/audit").status()).isEqualTo(403);
    }

    @Test
    void administratorsCannotLockThemselvesOut() {
        Person other = newPerson("second", access("sso", "ADMINISTRATOR"));
        Browser browser = signedIn(other);
        assertThat(changeAccess(browser, other.id()).message()).contains("your own access");
        assertThat(browser.post("/api/admin/accounts/" + other.id() + "/status", Map.of("enabled", false)).status()).isEqualTo(403);
        assertThat(browser.post("/api/admin/accounts/" + other.id() + "/reset-password", Map.of()).status()).isEqualTo(403);
    }

    /** Two administrators removing each other at the same moment must not leave the SSO without any. */
    @Test
    void oneAdministratorAlwaysRemains() throws Exception {
        Person one = newPerson("duelA", access("sso", "ADMINISTRATOR"));
        Person two = newPerson("duelB", access("sso", "ADMINISTRATOR"));
        Browser first = signedIn(one);
        Browser second = signedIn(two);
        jdbc.sql("UPDATE account SET enabled = false WHERE id NOT IN (CAST(:one AS uuid), CAST(:two AS uuid))")
                .param("one", one.id()).param("two", two.id()).update();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> a = executor.submit(() -> first.post("/api/admin/accounts/" + two.id() + "/status", Map.of("enabled", false)).status());
            Future<Integer> b = executor.submit(() -> second.post("/api/admin/accounts/" + one.id() + "/status", Map.of("enabled", false)).status());
            a.get();
            b.get();
            assertThat(jdbc.sql("SELECT count(*) FROM account WHERE enabled").query(Integer.class).single()).isEqualTo(1);
        } finally {
            jdbc.sql("UPDATE account SET enabled = true").update();
        }
    }

    @Test
    void roleAndPermissionsMustBelongToTheApplication() {
        Map<String, Object> mixed = Map.of("applicationId", application("reception").path("id").asString(),
                "roleId", idOf(application("sso").path("roles"), "ADMINISTRATOR"), "extraPermissionIds", List.of());
        assertThat(create(admin, uniqueName("mixed"), mixed).status()).isEqualTo(400);
        Map<String, Object> foreign = Map.of("applicationId", application("reception").path("id").asString(),
                "roleId", idOf(application("reception").path("roles"), "RECEPTIONIST"),
                "extraPermissionIds", List.of(idOf(application("sso").path("permissions"), "accounts.manage")));
        assertThat(create(admin, uniqueName("foreign"), foreign).status()).isEqualTo(400);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE username LIKE 'mixed%' OR username LIKE 'foreign%'")
                .query(Integer.class).single()).as("nothing half-done is left behind").isZero();
    }

    @Test
    void listCanBeSearchedAndFiltered() {
        Person person = newPerson("find_me", access("reception", "RECEPTIONIST"));
        newPerson("findXme");
        assertThat(admin.get("/api/admin/accounts?search=FIND_ME").json().path("total").asInt()).as("_ is not a wildcard").isEqualTo(1);
        String reception = application("reception").path("id").asString();
        assertThat(admin.get("/api/admin/accounts?search=find&applicationId=" + reception).json().path("total").asInt()).isEqualTo(1);
        admin.post("/api/admin/accounts/" + person.id() + "/status", Map.of("enabled", false));
        assertThat(admin.get("/api/admin/accounts?search=find&status=DISABLED").json().path("total").asInt()).isEqualTo(1);
        assertThat(admin.get("/api/admin/accounts?search=find&status=NEVER_SIGNED_IN").json().path("total").asInt()).isZero();
    }

    @Test
    void portalShowsEveryApplicationAndMarksTheOnesThatOpen() {
        JsonNode tiles = signedIn(newPerson("noaccess")).get("/api/portal/applications").json();
        assertThat(tiles.path(0).path("name").asString()).isEqualTo("Reception & Vehicle Management");
        assertThat(tiles.path(0).path("roleName").isNull()).isTrue();
        assertThat(tiles.path(0).path("launchUrl").isNull()).isTrue();
        JsonNode own = signedIn(newPerson("hasaccess", access("reception", "RECEPTIONIST"))).get("/api/portal/applications").json();
        assertThat(own.path(0).path("launchUrl").asString()).isEqualTo("http://reception.test:5173/api/auth/login/sso");
        assertThat(own.toString()).doesNotContain("\"sso\"").doesNotContain("CIABOC SSO");
    }

    @Test
    void everyChangeIsInTheActivityLogAndStaysThere() {
        Person person = newPerson("logged", access("reception", "RECEPTIONIST"));
        changeAccess(admin, person.id(), access("reception", "ADMIN"));
        JsonNode entries = admin.get("/api/admin/audit?kind=CHANGES&accountId=" + person.id()).json().path("entries");
        assertThat(entries.path(0).path("action").asString()).isEqualTo("ACCESS_CHANGED");
        assertThat(entries.path(0).path("detail").asString()).contains("Receptionist → Administrator");
        assertThat(entries.path(0).path("actorName").asString()).isEqualTo("First Administrator");
        assertThat(entries.path(0).path("ipAddress").asString()).isNotBlank();
        assertThat(entries.path(1).path("action").asString()).isEqualTo("ACCOUNT_CREATED");

        assertThatThrownBy(() -> jdbc.sql("DELETE FROM audit_event").update())
                .hasMessageContaining("cannot be changed or deleted");
        assertThat(admin.get("/api/admin/overview").json().path("days").size()).isEqualTo(14);
    }
}
