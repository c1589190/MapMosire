package com.mapmosire.model;

import java.util.List;

/** Validation result for map integrity checks. */
public record ValidationResult(
        boolean valid,
        List<String> errors,
        List<String> warnings
) {
    public static ValidationResult ok() {
        return new ValidationResult(true, List.of(), List.of());
    }

    public static ValidationResult fail(List<String> errors) {
        return new ValidationResult(false, errors, List.of());
    }

    public static ValidationResult fail(String error) {
        return fail(List.of(error));
    }
}
