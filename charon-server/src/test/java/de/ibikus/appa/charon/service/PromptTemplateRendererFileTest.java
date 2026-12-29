package de.ibikus.appa.charon.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptTemplateRendererFileTest {

    @Test
    public void substitutesPathAndFileContent() {
        MessageTemplate t = new MessageTemplate("assistant", "File path={{path}}\nContent:\n{{fileContent}}");
        List<MessageTemplate> templates = List.of(t);

        PromptTemplateRenderer renderer = new PromptTemplateRenderer(false);

        Map<String, Object> params = Map.of(
                "path", "some/dir/file.txt",
                "fileContent", "line1\nline2"
        );

        List<Map<String, Object>> res = renderer.render(templates, params);

        assertEquals(1, res.size());
        Map<String, Object> msg = res.get(0);
        assertEquals("assistant", msg.get("role"));
        assertEquals("File path=some/dir/file.txt\nContent:\nline1\nline2", msg.get("content"));
    }
}
