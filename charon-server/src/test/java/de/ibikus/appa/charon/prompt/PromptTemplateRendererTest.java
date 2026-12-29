package de.ibikus.appa.charon.prompt;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.prompt.PromptMessage;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptTemplateRendererTest {

    private static String text(PromptMessage message) {
        return ((Content.Text) message.content()).text();
    }

    @Test
    public void render_happyPath() {
        MessageTemplate t1 = new MessageTemplate("system", "Hello {{name}}!");
        MessageTemplate t2 = new MessageTemplate("user", "Your id is {{id}}");
        List<MessageTemplate> templates = List.of(t1, t2);

        Map<String, Object> params = new HashMap<>();
        params.put("name", "Dmitry");
        params.put("id", 42);

        PromptTemplateRenderer r = new PromptTemplateRenderer();
        List<PromptMessage> res = r.render(templates, params);

        assertEquals(2, res.size());
        assertEquals(PromptMessage.Role.USER, res.get(0).role(), "MCP has no system role");
        assertEquals("Hello Dmitry!", text(res.get(0)));
        assertEquals(PromptMessage.Role.USER, res.get(1).role());
        assertEquals("Your id is 42", text(res.get(1)));
    }

    @Test
    public void render_missingParam_nonStrict_emptyString() {
        MessageTemplate t = new MessageTemplate("user", "Hello {{missing}} world");
        List<MessageTemplate> templates = List.of(t);

        PromptTemplateRenderer r = new PromptTemplateRenderer(false);
        List<PromptMessage> res = r.render(templates, Map.of());

        assertEquals(1, res.size());
        assertEquals("Hello  world", text(res.get(0)));
    }

    @Test
    public void render_missingParam_strict_throws() {
        MessageTemplate t = new MessageTemplate("user", "Hello {{missing}} world");
        List<MessageTemplate> templates = List.of(t);

        PromptTemplateRenderer r = new PromptTemplateRenderer(true);
        assertThrows(IllegalArgumentException.class, () -> r.render(templates, Map.of()));
    }

    @Test
    public void render_preservesNewlines() {
        MessageTemplate t = new MessageTemplate("assistant", "Line1\n{{body}}\nLine3");
        List<MessageTemplate> templates = List.of(t);

        Map<String, Object> params = Map.of("body", "mid\nmore");
        PromptTemplateRenderer r = new PromptTemplateRenderer(false);
        List<PromptMessage> res = r.render(templates, params);

        assertEquals("Line1\nmid\nmore\nLine3", text(res.get(0)));
    }
}
