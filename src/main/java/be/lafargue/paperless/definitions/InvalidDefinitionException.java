package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.validation.ValidationError;

import java.util.List;

public class InvalidDefinitionException extends RuntimeException {

    private final List<ValidationError> errors;

    public InvalidDefinitionException(List<ValidationError> errors) {
        super(errors.stream().map(e -> e.messageKey() + e.messageArgs())
                .reduce((a, b) -> a + " " + b).orElse(""));
        this.errors = errors;
    }

    public List<ValidationError> errors() {
        return errors;
    }
}
