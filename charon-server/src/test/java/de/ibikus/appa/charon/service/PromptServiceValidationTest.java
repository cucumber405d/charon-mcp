package de.ibikus.appa.charon.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class PromptServiceValidationTest {

    private PromptLoader loader;
    private PromptParamResolver resolver;
    private PromptTemplateRenderer renderer;
    private PromptArgumentsValidator validator;
    private PromptService service;

    @BeforeEach
    void setUp() {
        loader = Mockito.mock(PromptLoader.class);
        resolver = Mockito.mock(PromptParamResolver.class);
        renderer = Mockito.mock(PromptTemplateRenderer.class);
        validator = Mockito.mock(PromptArgumentsValidator.class);
        service = new PromptService(loader, resolver, renderer, validator);
    }

    @Test
    void missingPath_throwsIllegalArgumentException() {
        PromptDefinition def = new PromptDefinition();
        def.setName("p1");
        def.setInputSchema(Map.of(
                "required", java.util.List.of("path"),
                "properties", Map.of("path", Map.of("type", "string"))
        ));
        def.setMessagesTemplate(java.util.List.of(new MessageTemplate("system", "ok")));

        when(loader.getByName("p1")).thenReturn(def);

        // make validator throw IllegalArgumentException to simulate missing required param
        doThrow(new IllegalArgumentException("missing required 'path'"))
                .when(validator).validate(any(), any());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.getPromptMessages("p1", Map.of()));
        assertTrue(ex.getMessage().contains("missing required"));

        verify(resolver, never()).resolve(any());
        verify(renderer, never()).render(any(), any());
    }
}
