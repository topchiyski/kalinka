package academy.shelf;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * The Shelf's error body (Shelf API, Errors). It has {@code error} and {@code message}, and {@code fields} only
 * on {@code VALIDATION_FAILED}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ShelfError(String error, String message, List<FieldError> fields) {

    /** One field that failed validation, and what it must be. */
    public record FieldError(String field, String message) {
    }

    static ShelfError of(String error, String message) {
        return new ShelfError(error, message, null);
    }
}
