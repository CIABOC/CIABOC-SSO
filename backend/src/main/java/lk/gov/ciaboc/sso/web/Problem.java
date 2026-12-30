package lk.gov.ciaboc.sso.web;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** A request that cannot be done, with a message written for the person at the screen. */
public class Problem extends RuntimeException {

    private final HttpStatus status;
    private final Map<String, String> fields;

    private Problem(HttpStatus status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fields = fields;
    }

    public static Problem of(HttpStatus status, String message) {
        return new Problem(status, message, Map.of());
    }

    public static Problem notFound(String message) {
        return of(HttpStatus.NOT_FOUND, message);
    }

    public static Problem conflict(String message) {
        return of(HttpStatus.CONFLICT, message);
    }

    public static Problem forbidden(String message) {
        return of(HttpStatus.FORBIDDEN, message);
    }

    /** Something typed into one field is wrong; the page shows the message next to that field. */
    public static Problem field(String field, String message) {
        return new Problem(HttpStatus.BAD_REQUEST, message, Map.of(field, message));
    }

    public HttpStatus status() {
        return status;
    }

    public Map<String, String> fields() {
        return fields;
    }
}
