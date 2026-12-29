package de.ibikus.appa.charon.prompt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptArgumentsValidatorTest {

    private PromptArgumentsValidator validator;

    @BeforeEach
    void setUp() {
        validator = new PromptArgumentsValidator();
    }

    @Test
    void validSchema_accepts() {
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "name", Map.of("type", "string"),
                        "age", Map.of("type", "integer")
                ),
                "required", java.util.List.of("name")
        );

        Map<String, Object> data = Map.of("name", "Alice", "age", 30);

        assertDoesNotThrow(() -> validator.validate(schema, data));
    }

    @Test
    void invalidSchema_throwsWithDetails() {
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "name", Map.of("type", "string"),
                        "age", Map.of("type", "integer")
                ),
                "required", java.util.List.of("name", "age")
        );

        Map<String, Object> data = Map.of("name", "Bob", "age", "not-a-number");

        PromptValidationException ex = assertThrows(PromptValidationException.class, () -> validator.validate(schema, data));
        assertNotNull(ex.getErrors());
        assertFalse(ex.getErrors().isEmpty());
        // check first error has path/message
        PromptValidationError e = ex.getErrors().get(0);
        assertNotNull(e.getPath());
        assertNotNull(e.getMessage());
    }

    @Test
    void stringArgumentsAreConvertedToTheDeclaredTypes() {
        Map<String, Object> schema = Map.of("type", "object", "properties", Map.of(
                "count", Map.of("type", "integer", "minimum", 1),
                "ratio", Map.of("type", "number"),
                "flag", Map.of("type", "boolean"),
                "code", Map.of("type", "string")));

        Map<String, Object> converted = validator.convertAndValidate(schema,
                Map.of("count", "5", "ratio", "0.5", "flag", "true", "code", "007"));

        assertEquals(Map.of("count", 5L, "ratio", 0.5, "flag", true, "code", "007"), converted);
        assertThrows(PromptValidationException.class, () -> validator.convertAndValidate(schema, Map.of("count", "five")));
        assertThrows(PromptValidationException.class, () -> validator.convertAndValidate(schema, Map.of("count", "0")));
        assertThrows(PromptValidationException.class, () -> validator.convertAndValidate(schema, Map.of("flag", "maybe")));
    }
}
