package lk.gov.ciaboc.sso;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

/**
 * The whole SSO on a real port with a real PostgreSQL. Tests use {@link Browser} for a person and
 * {@link #receivedSignOuts} for what a connected application is told.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.allow-bean-definition-overriding=true",
        "sso.url=http://sso.test:9000",
        "sso.secret-key=test-only-secret-key-with-more-than-32-characters",
        "sso.admin.username=admin",
        "sso.admin.password=first-start-7421",
        "sso.admin.full-name=First Administrator",
        "sso.admin.reset=false",
        "sso.reception.url=http://reception.test:5173, http://192.168.1.50:5173/",
        "sso.reception.client-secret=" + SsoTest.RECEPTION_SECRET})
@Import(SsoTest.FastPasswords.class)
abstract class SsoTest {

    static final String RECEPTION_SECRET = "reception-test-secret-0123456789-abcdef";
    static final String RECEPTION_CALLBACK = "http://reception.test:5173/api/auth/callback/sso";
    static final String ADMIN_PASSWORD = "Changed-key-9317";

    /** Sign-out tokens that reached the pretend application, and the status it answers with. */
    static final BlockingQueue<String> receivedSignOuts = new LinkedBlockingQueue<>();
    static final AtomicInteger applicationAnswer = new AtomicInteger(200);

    private static final AtomicInteger counter = new AtomicInteger();
    private static final PostgreSQLContainer database = new PostgreSQLContainer("postgres:18-alpine");
    private static final HttpServer application;

    static {
        database.start();
        try {
            application = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        application.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(applicationAnswer.get(), -1);
            exchange.close();
            receivedSignOuts.add(URLDecoder.decode(body.substring("logout_token=".length()), StandardCharsets.UTF_8));
        });
        application.start();
    }

    @DynamicPropertySource
    static void connections(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
        registry.add("sso.reception.backend-url", SsoTest::applicationAddress);
    }

    /** The real setting takes a quarter of a second per password, on purpose. Tests do not need that. */
    @TestConfiguration
    static class FastPasswords {
        @Bean
        PasswordEncoder passwordEncoder() {
            return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(4)));
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JwtDecoder jwtDecoder;

    /** The first administrator, signed in with the password from the settings already replaced. */
    Browser admin;

    @BeforeEach
    void signInAdministrator() {
        applicationAnswer.set(200);
        // Tests sign in wrongly on purpose; none of them may lock out the administrator or the address for the next one.
        admin = browser();
        if (admin.signIn("admin", ADMIN_PASSWORD).status() != 200) {
            assertThat(admin.signIn("admin", "first-start-7421").status()).isEqualTo(200);
            assertThat(admin.post("/api/account/password", Map.of("newPassword", ADMIN_PASSWORD)).status()).isEqualTo(204);
        }
        waitForSignOuts();
        receivedSignOuts.clear();
    }

    static String applicationAddress() {
        return "http://localhost:" + application.getAddress().getPort();
    }

    Browser browser() {
        return new Browser(port);
    }

    static String uniqueName(String prefix) {
        return prefix + counter.incrementAndGet();
    }

    /** A person with a password of their own, as after their first sign-in. */
    record Person(String id, String username, String password) {
    }

    @SafeVarargs
    final Person newPerson(String prefix, Map<String, Object>... access) {
        String username = uniqueName(prefix);
        Browser.Answer created = admin.post("/api/admin/accounts", Map.of(
                "details", Map.of("username", username, "fullName", "Person " + username), "access", List.of(access)));
        assertThat(created.status()).as(created.body()).isEqualTo(201);
        String password = "My-own-key-" + (1000 + counter.get());
        Browser first = browser();
        assertThat(first.signIn(username, created.json().path("temporaryPassword").asString()).status()).isEqualTo(200);
        assertThat(first.post("/api/account/password", Map.of("newPassword", password)).status()).isEqualTo(204);
        first.post("/api/auth/logout", Map.of());
        return new Person(created.json().path("id").asString(), username, password);
    }

    Browser signedIn(Person person) {
        Browser browser = browser();
        assertThat(browser.signIn(person.username(), person.password()).status()).isEqualTo(200);
        return browser;
    }

    /** One entry of the access list: an application, a role there, and extra permissions, all by their codes. */
    Map<String, Object> access(String clientId, String roleCode, String... extraPermissions) {
        JsonNode application = application(clientId);
        return Map.of("applicationId", application.path("id").asString(), "roleId", idOf(application.path("roles"), roleCode),
                "extraPermissionIds", List.of(extraPermissions).stream().map(code -> idOf(application.path("permissions"), code)).toList());
    }

    JsonNode application(String clientId) {
        for (JsonNode application : admin.get("/api/admin/catalog").json()) {
            if (application.path("clientId").asString().equals(clientId)) {
                return application;
            }
        }
        throw new AssertionError("No application " + clientId);
    }

    static String idOf(JsonNode items, String code) {
        for (JsonNode item : items) {
            if (item.path("code").asString().equals(code)) {
                return item.path("id").asString();
            }
        }
        throw new AssertionError("No " + code + " in " + items);
    }

    /** The next sign-out message the application receives, checked against the published keys and decoded. */
    Jwt nextSignOut() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri("http://localhost:" + port + "/oauth2/jwks")
                .jwtProcessorCustomizer(processor -> processor.setJWSTypeVerifier(
                        new DefaultJOSEObjectTypeVerifier<>(new JOSEObjectType("logout+jwt")))).build();
        decoder.setJwtValidator(new JwtTimestampValidator());   // the default one insists on the type "JWT"
        try {
            String token = receivedSignOuts.poll(8, TimeUnit.SECONDS);
            assertThat(token).as("a sign-out message within 8 seconds").isNotNull();
            return decoder.decode(token);
        } catch (InterruptedException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Waits until nothing is left to deliver, so that an empty queue really means "was not told". */
    void waitForSignOuts() {
        long end = System.currentTimeMillis() + 8000;
        while (jdbc.sql("SELECT count(*) FROM sign_out_notice").query(Integer.class).single() > 0) {
            assertThat(System.currentTimeMillis()).as("sign-out messages are delivered within 8 seconds").isLessThan(end);
            try {
                Thread.sleep(50);
            } catch (InterruptedException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }
}
