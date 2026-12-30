package lk.gov.ciaboc.sso.web;

import java.util.Map;

/** Body of every error answer: a message to show, and messages for individual fields if there are any. */
public record ApiError(String message, Map<String, String> fields) {

    public static ApiError of(String message) {
        return new ApiError(message, Map.of());
    }
}
