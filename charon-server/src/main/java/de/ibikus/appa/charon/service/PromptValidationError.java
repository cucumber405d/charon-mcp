package de.ibikus.appa.charon.service;

public class PromptValidationError {
    private final String path;
    private final String message;

    public PromptValidationError(String path, String message) {
        this.path = path == null ? "" : path;
        this.message = message == null ? "" : message;
    }

    public String getPath() {
        return path;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return "PromptValidationError{path='" + path + "', message='" + message + "'}";
    }
}
