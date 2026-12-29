package de.ibikus.appa.charon.prompt;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.prompt.PromptMessage;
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

        List<PromptMessage> res = renderer.render(templates, params);

        assertEquals(1, res.size());
        PromptMessage msg = res.get(0);
        assertEquals(PromptMessage.Role.ASSISTANT, msg.role());
        assertEquals("File path=some/dir/file.txt\nContent:\nline1\nline2", ((Content.Text) msg.content()).text());
    }
}
