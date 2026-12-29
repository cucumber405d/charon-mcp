package de.ibikus.mcpserver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.ibikus.mcpserver.dto.PromptDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class PromptServiceTest {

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
    void listPrompts_returnsDtos() {
        PromptDefinition d1 = new PromptDefinition();
        d1.setName("p1");
        d1.setDescription("desc1");
        d1.setInputSchema(Map.of("type", "object"));

        PromptDefinition d2 = new PromptDefinition();
        d2.setName("p2");
        d2.setDescription("desc2");
        d2.setInputSchema(Map.of("type", "object"));

        when(loader.getAll()).thenReturn(Map.of("p1", d1, "p2", d2));

        List<PromptDto> list = service.listPrompts();
        assertEquals(2, list.size());
        // names present
        assertTrue(list.stream().anyMatch(p -> "p1".equals(p.getName()) && "desc1".equals(p.getDescription())));
        assertTrue(list.stream().anyMatch(p -> "p2".equals(p.getName()) && "desc2".equals(p.getDescription())));

        // inputSchema present as JsonNode
        PromptDto dto = list.stream().filter(p -> "p1".equals(p.getName())).findFirst().orElse(null);
        assertNotNull(dto);
        JsonNode node = dto.getInputSchema();
        assertNotNull(node);
        assertEquals("object", node.get("type").asText());
    }

    @Test
    void getPromptMessages_happyPath_resolvesAndRenders() {
        PromptDefinition def = new PromptDefinition();
        def.setName("p1");
        def.setInputSchema(Map.of());
        MessageTemplate mt = new MessageTemplate("system", "Hello {{who}}");
        def.setMessagesTemplate(List.of(mt));
        def.setVersion("v1");

        when(loader.getByName("p1")).thenReturn(def);

        when(resolver.resolve(any())).thenReturn(Map.of("who", "world"));

        when(renderer.render(any(), any())).thenReturn(List.of(Map.of("role", "system", "content", "Hello world")));

        Map<String, Object> result = service.getPromptMessages("p1", Map.of("who", "world"));

        assertNotNull(result);
        assertTrue(result.containsKey("messages"));
        List<?> messages = (List<?>) result.get("messages");
        assertEquals(1, messages.size());
        Map<?, ?> m = (Map<?, ?>) messages.get(0);
        assertEquals("system", m.get("role"));
        assertEquals("Hello world", m.get("content"));

        verify(loader, times(1)).getByName("p1");
        verify(resolver, times(1)).resolve(any());
        verify(renderer, times(1)).render(eq(def.getMessagesTemplate()), any());
    }

    @Test
    void getPromptMessages_validationFails_throws() {
        PromptDefinition def = new PromptDefinition();
        def.setName("p1");
        def.setInputSchema(Map.of(
                "required", List.of("x"),
                "properties", Map.of("x", Map.of("type", "string"))
        ));
        def.setMessagesTemplate(List.of(new MessageTemplate("system", "ok")));

        when(loader.getByName("p1")).thenReturn(def);

        // make validator throw
        doThrow(new PromptValidationException(java.util.List.of(new PromptValidationError("/x", "missing")))).when(validator).validate(any(), any());

        PromptValidationException ex = assertThrows(PromptValidationException.class, () -> service.getPromptMessages("p1", Map.of()));
        assertNotNull(ex.getErrors());
        assertFalse(ex.getErrors().isEmpty());

        verify(resolver, never()).resolve(any());
        verify(renderer, never()).render(any(), any());
    }
}