package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.config.PromptProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptLoaderTest {

    @TempDir
    Path tempDir;

    private Path write(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    @Test
    public void happyPath_loadsValidPrompt() throws Exception {
        String yaml = "name: test-prompt\n" +
                "description: A test prompt\n" +
                "inputSchema:\n" +
                "  type: object\n" +
                "messagesTemplate:\n" +
                "  - role: system\n" +
                "    content: 'Hello'\n";

        write("prompt1.yml", yaml);

        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(false);

        PromptLoader loader = new PromptLoader(props);
        Map<String, PromptDefinition> all = loader.loadAll();

        assertNotNull(all);
        assertEquals(1, all.size());
        PromptDefinition def = all.get("test-prompt");
        assertNotNull(def);
        assertEquals("A test prompt", def.getDescription());
        assertNotNull(def.getInputSchema());
        assertNotNull(def.getMessagesTemplate());
        assertEquals(1, def.getMessagesTemplate().size());
    }

    @Test
    public void badYaml_skippedWhenNotFailFast() throws Exception {
        // invalid YAML (syntax)
        String bad = "name: bad-prompt\ninputSchema: [not-a-map\n";
        write("bad.yml", bad);

        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(false);

        PromptLoader loader = new PromptLoader(props);
        Map<String, PromptDefinition> all = loader.loadAll();

        // should skip bad file and return empty map
        assertNotNull(all);
        assertTrue(all.isEmpty());
    }

    @Test
    public void badYaml_throwsWhenFailFast() throws Exception {
        String bad = "name: bad-prompt\ninputSchema: [not-a-map\n";
        write("bad.yml", bad);

        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(true);

        PromptLoader loader = new PromptLoader(props);
        assertThrows(RuntimeException.class, loader::loadAll);
    }

    @Test
    public void duplicateName_behavior() throws Exception {
        String yaml1 = "name: dup\ninputSchema:\n  type: object\nmessagesTemplate:\n  - role: system\n    content: 'one'\n";
        String yaml2 = "name: dup\ninputSchema:\n  type: object\nmessagesTemplate:\n  - role: system\n    content: 'two'\n";
        write("a.yml", yaml1);
        write("b.yml", yaml2);

        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(false);

        PromptLoader loader = new PromptLoader(props);
        Map<String, PromptDefinition> all = loader.loadAll();

        // with failFast=false the first wins, second is skipped
        assertEquals(1, all.size());
        PromptDefinition def = all.get("dup");
        assertNotNull(def);
        assertEquals("one", def.getMessagesTemplate().get(0).getContent());

        // now with failFast=true it should throw
        props.setFailFast(true);
        PromptLoader loader2 = new PromptLoader(props);
        assertThrows(IllegalStateException.class, loader2::loadAll);
    }
}
