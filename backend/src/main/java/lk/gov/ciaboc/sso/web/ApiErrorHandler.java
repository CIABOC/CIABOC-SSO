package lk.gov.ciaboc.sso.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns every failure of the JSON API into an {@link ApiError} with a fitting status. */
@RestControllerAdvice(annotations = RestController.class)
class ApiErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    /** Database rules that two people saving at the same moment can still run into. */
    private static final Map<String, Problem> UNIQUE = Map.of(
            "ux_account_username", Problem.field("username", "This username is already taken"),
            "ux_account_email", Problem.field("email", "Another account already uses this email address"),
            "ux_application_client_id", Problem.field("clientId", "Another application already uses this client ID"),
            "ux_app_role_code", Problem.field("code", "This role code already exists"),
            "ux_app_permission_code", Problem.field("code", "This permission code already exists"));

    @ExceptionHandler
    ResponseEntity<ApiError> problem(Problem problem) {
        return ResponseEntity.status(problem.status()).body(new ApiError(problem.getMessage(), problem.fields()));
    }

    @ExceptionHandler
    ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError("Check the highlighted fields.", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ResponseEntity<ApiError> unreadable(Exception ex) {
        return ResponseEntity.badRequest().body(ApiError.of("The request could not be read. Check the values entered."));
    }

    @ExceptionHandler
    ResponseEntity<ApiError> changedMeanwhile(OptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of("Somebody else changed this at the same time. Reload the page and try again."));
    }

    @ExceptionHandler
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException ex) {
        String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
        for (Map.Entry<String, Problem> rule : UNIQUE.entrySet()) {
            if (cause.contains(rule.getKey())) {
                return problem(rule.getValue());
            }
        }
        log.warn("Data integrity violation: {}", cause);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of("This conflicts with existing data. Reload the page and try again."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return ResponseEntity.internalServerError()
                .body(ApiError.of("Something went wrong. Try again, or tell the system administrator."));
    }
}
