package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.config.PromptProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptLoaderAdditionalTest {

    @TempDir
    Path tempDir;

    private Path write(String name, String content) throws Exception {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    @Test
    public void loadsTwoPromptsFromDirectory() throws Exception {
        String yaml1 = "name: p-one\n" +
                "description: first prompt\n" +
                "inputSchema:\n  type: object\n" +
                "messagesTemplate:\n  - role: system\n    content: 'one'\n";
        String yaml2 = "name: p-two\n" +
                "description: second prompt\n" +
                "inputSchema:\n  type: object\n" +
                "messagesTemplate:\n  - role: system\n    content: 'two'\n";

        write("one.yml", yaml1);
        write("two.yml", yaml2);

        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(false);

        PromptLoader loader = new PromptLoader(props);
        Map<String, PromptDefinition> all = loader.loadAll();

        assertNotNull(all);
        assertEquals(2, all.size());
        assertTrue(all.containsKey("p-one"));
        assertTrue(all.containsKey("p-two"));

        PromptDefinition p1 = all.get("p-one");
        assertEquals("first prompt", p1.getDescription());
        PromptDefinition p2 = all.get("p-two");
        assertEquals("second prompt", p2.getDescription());
    }
}
