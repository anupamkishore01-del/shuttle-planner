package com.campus.shuttle.io;

import java.util.List;

/** Thrown when one or more CSV rows fail validation. Carries every error found. */
public class ValidationException extends RuntimeException {
    private final List<String> errors;
    public ValidationException(List<String> errors) {
        super(errors.size() + " validation error(s):\n  - " + String.join("\n  - ", errors));
        this.errors = errors;
    }
    public List<String> errors() { return errors; }
}
