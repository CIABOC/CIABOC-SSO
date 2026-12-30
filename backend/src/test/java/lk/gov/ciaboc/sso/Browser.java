package lk.gov.ciaboc.sso;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** One browser window: keeps cookies, sends the CSRF header like the real pages do, and does not follow redirects. */
final class Browser {

    private static final JsonMapper JSON = new JsonMapper();
    static final String VERIFIER = "a-code-verifier-that-is-long-enough-for-pkce-0123456789";

    record Answer(int status, String location, String body, HttpHeaders headers) {
        JsonNode json() {
            return JSON.readTree(body);
        }

        String message() {
            return json().path("message").asString();
        }
    }

    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final String base;

    Browser(int port) {
        this.base = "http://localhost:" + port;
    }

    Answer signIn(String username, String password) {
        return post("/api/auth/login", Map.of("username", username, "password", password));
    }

    Answer get(String path) {
        return send(request(path).GET());
    }

    Answer post(String path, Object body) {
        return write("POST", path, body);
    }

    Answer put(String path, Object body) {
        return write("PUT", path, body);
    }

    Answer delete(String path) {
        return write("DELETE", path, null);
    }

    private Answer write(String method, String path, Object body) {
        if (cookie("SSO-XSRF-TOKEN") == null) {
            get("/api/auth/csrf");
        }
        HttpRequest.Builder request = request(path).header("X-SSO-XSRF-TOKEN", cookie("SSO-XSRF-TOKEN"))
                .header("Content-Type", "application/json");
        return send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))));
    }

    HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(base + path)).header("Accept", "application/json");
    }

    Answer send(HttpRequest.Builder request) {
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Answer(response.statusCode(), response.headers().firstValue("Location").orElse(null), response.body(),
                    response.headers());
        } catch (IOException | InterruptedException ex) {
            throw new IllegalStateException(ex);
        }
    }

    String cookie(String name) {
        return cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ what a connected application does

    static String authorizeUrl(String clientId, String redirectUri) {
        try {
            String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
            return "/oauth2/authorize?" + form(Map.of("response_type", "code", "client_id", clientId, "redirect_uri", redirectUri,
                    "scope", "openid profile email", "state", "state-1", "nonce", "nonce-1",
                    "code_challenge", challenge, "code_challenge_method", "S256"));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Opens an application that uses this SSO, and returns the one-time code it receives. */
    String codeFor(String clientId, String redirectUri) {
        Answer answer = get(authorizeUrl(clientId, redirectUri));
        if (answer.location() == null || !answer.location().startsWith(redirectUri + "?code=")) {
            throw new AssertionError("Expected a code but got " + answer);
        }
        String code = answer.location().substring((redirectUri + "?code=").length());
        return code.substring(0, code.indexOf('&'));
    }

    /** The application's server exchanges the code for tokens. */
    Answer exchange(String clientId, String clientSecret, String redirectUri, String code) {
        return send(request("/oauth2/token")
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                        (clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(Map.of("grant_type", "authorization_code", "code", code,
                        "redirect_uri", redirectUri, "code_verifier", VERIFIER)))));
    }

    static String form(Map<String, String> values) {
        return values.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
