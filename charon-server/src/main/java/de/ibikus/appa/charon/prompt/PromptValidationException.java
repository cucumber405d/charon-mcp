package de.ibikus.appa.charon.prompt;

import java.util.List;

import de.ibikus.appa.charon.api.error.ClientSafeException;

public class PromptValidationException extends RuntimeException implements ClientSafeException {
    private final List<PromptValidationError> errors;

    public PromptValidationException(List<PromptValidationError> errors) {
        super(buildMessage(errors));
        this.errors = errors;
    }

    private static String buildMessage(List<PromptValidationError> errors) {
        if (errors == null || errors.isEmpty()) return "Argument validation failed (0 errors)";
        StringBuilder sb = new StringBuilder();
        sb.append("Argument validation failed (").append(errors.size()).append(" error(s)):");
        for (PromptValidationError e : errors) {
            sb.append(" ").append(e.toString()).append(";");
        }
        return sb.toString();
    }

    public List<PromptValidationError> getErrors() {
        return errors;
    }
}
