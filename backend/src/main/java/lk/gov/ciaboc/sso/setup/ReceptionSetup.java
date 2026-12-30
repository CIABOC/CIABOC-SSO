package lk.gov.ciaboc.sso.setup;

import java.time.Clock;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lk.gov.ciaboc.sso.application.AppPermission;
import lk.gov.ciaboc.sso.application.AppPermissionRepository;
import lk.gov.ciaboc.sso.application.AppRole;
import lk.gov.ciaboc.sso.application.AppRoleRepository;
import lk.gov.ciaboc.sso.application.ApplicationForm;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.application.ClientType;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.config.SsoProperties;
import lk.gov.ciaboc.sso.web.Times;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connects the reception application (RM-VM) on the first start with RECEPTION_URL set, so nobody has to type its
 * addresses, roles and permissions by hand. It happens once; later changes are made in the admin pages.
 *
 * <p>The permission codes are the ones the reception application checks. The three roles are the ones it had before.
 */
@Component
@Order(2)
class ReceptionSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReceptionSetup.class);
    private static final String STEP = "connect-reception";
    private static final int MIN_SECRET_LENGTH = 32;

    private final SsoProperties.Reception reception;
    private final ApplicationRepository applications;
    private final AppPermissionRepository permissions;
    private final AppRoleRepository roles;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final JdbcClient jdbc;
    private final Clock clock;

    ReceptionSetup(SsoProperties properties, ApplicationRepository applications, AppPermissionRepository permissions,
            AppRoleRepository roles, PasswordEncoder encoder, AuditService audit, JdbcClient jdbc, Clock clock) {
        this.reception = properties.reception();
        this.applications = applications;
        this.permissions = permissions;
        this.roles = roles;
        this.encoder = encoder;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (reception.url() == null || reception.url().isBlank() || alreadyDone()) {
            return;
        }
        if (reception.clientSecret() == null || reception.clientSecret().length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("RECEPTION_CLIENT_SECRET must be a random value of at least "
                    + MIN_SECRET_LENGTH + " characters, and the same value must be set in the reception application.");
        }
        // The same application can have several addresses, for example an IP address and a name. The first is the portal tile.
        List<String> sites = addresses(reception.url());
        String backend = reception.backendUrl() == null || reception.backendUrl().isBlank() ? sites.getFirst()
                : addresses(reception.backendUrl()).getFirst();

        ApplicationForm form = new ApplicationForm("reception", ClientType.WEB, "Reception & Vehicle Management",
                "Visitors, item custody and vehicles at the gate", "door-open",
                sites.getFirst() + "/api/auth/login/sso",
                sites.stream().map(site -> site + "/api/auth/callback/sso").toList(),
                sites.stream().map(site -> site + "/login").toList(),
                backend + "/api/auth/backchannel-logout");
        form.checkAddresses();

        ConnectedApplication application = new ConnectedApplication(form.clientId(), form.clientType(), clock.instant());
        application.describe(form.name(), form.description(), form.icon(), clock.instant());
        application.connect(form.launchUrl(), form.redirectUris(), form.signOutUris(), form.backchannelLogoutUrl(), clock.instant());
        application.setClientSecretHash(encoder.encode(reception.clientSecret()), clock.instant());
        applications.save(application);
        createRoles(application);
        jdbc.sql("INSERT INTO setup_step (name, done_at) VALUES (:name, :now)")
                .param("name", STEP).param("now", Times.param(clock.instant())).update();
        audit.entry(AuditAction.APPLICATION_CREATED).by(null, "System").in(application.getId(), application.getName())
                .detail("Connected on the first start, from the settings file").write();
        log.info("Connected the reception application at {}", sites);
    }

    private void createRoles(ConnectedApplication application) {
        Map<String, AppPermission> byCode = new LinkedHashMap<>();
        permission(byCode, application, "visitors.view", "View visitors", "See visitors, visit history, item custody and the dashboard");
        permission(byCode, application, "visitors.manage", "Work at reception", "Check visitors in and out, and take items into custody");
        permission(byCode, application, "visitors.edit", "Edit visitors", "Correct the details of a registered visitor");
        permission(byCode, application, "vehicles.view", "View vehicles", "See vehicles, gate entries and the vehicle dashboard");
        permission(byCode, application, "vehicles.manage", "Work at the gate", "Check vehicles in and out");
        permission(byCode, application, "settings.manage", "Manage reception settings",
                "Departments, people to meet, purposes, custody items and, together with \"View vehicles\", company vehicles");

        role(byCode, application, "ADMIN", "Administrator", "Sees everything, corrects visitors and manages the settings", 10,
                Set.of("visitors.view", "visitors.edit", "vehicles.view", "settings.manage"));
        role(byCode, application, "RECEPTIONIST", "Receptionist", "Works at the reception desk", 20,
                Set.of("visitors.view", "visitors.manage", "visitors.edit"));
        role(byCode, application, "VEHICLE_MANAGER", "Vehicle Manager", "Works at the vehicle gate", 30,
                Set.of("vehicles.view", "vehicles.manage"));
    }

    private void permission(Map<String, AppPermission> byCode, ConnectedApplication application, String code, String name, String description) {
        byCode.put(code, permissions.save(new AppPermission(application, code, name, description, (byCode.size() + 1) * 10)));
    }

    private void role(Map<String, AppPermission> byCode, ConnectedApplication application, String code, String name,
            String description, int order, Set<String> permissionCodes) {
        AppRole role = new AppRole(application, code, order);
        role.define(name, description, permissionCodes.stream().map(byCode::get).collect(Collectors.toSet()));
        roles.save(role);
    }

    private boolean alreadyDone() {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM setup_step WHERE name = :name)").param("name", STEP)
                .query(Boolean.class).single() || applications.findByClientId("reception").isPresent();
    }

    /** "https://192.168.1.50:8443, https://reception.local:8443/" without spaces and trailing slashes. */
    private static List<String> addresses(String commaSeparated) {
        return Arrays.stream(commaSeparated.split(",")).map(address -> address.strip().replaceAll("/+$", ""))
                .filter(address -> !address.isEmpty()).toList();
    }
}
