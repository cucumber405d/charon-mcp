package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.config.PromptProperties;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PromptLoaderExamplesTest {

    @Test
    public void examplesDirectory_parsesPromptYamlFiles() throws Exception {
        // resolve docs/prompts relative to current working directory to be robust in test runners
        // docs/ lives in the repository root, one level above the module directory
        Path projectRoot = Paths.get(System.getProperty("user.dir"));
        Path docsPrompts = projectRoot.resolve("docs").resolve("prompts").toAbsolutePath();
        if (!docsPrompts.toFile().exists()) {
            docsPrompts = projectRoot.resolveSibling("docs").resolve("prompts").toAbsolutePath();
        }
        assertTrue(docsPrompts.toFile().exists(), "docs/prompts directory must exist for this test (cwd=" + projectRoot + ")");

        PromptProperties props = new PromptProperties();
        props.setDir(docsPrompts.toString());
        props.setFailFast(true);

        PromptLoader loader = new PromptLoader(props);
        Map<String, PromptDefinition> all = loader.loadAll();

        // expect both prompts present
        assertTrue(all.containsKey("fs.summarize_file"), "fs.summarize_file should be loaded");
        assertTrue(all.containsKey("fs.first_lines"), "fs.first_lines should be loaded");

        PromptDefinition sum = all.get("fs.summarize_file");
        assertEquals("fs.summarize_file", sum.getName());
        assertNotNull(sum.getInputSchema(), "inputSchema was null for fs.summarize_file: " + sum);
        assertTrue(sum.getInputSchema().containsKey("properties"), "inputSchema keys=" + sum.getInputSchema().keySet());
        @SuppressWarnings("unchecked")
        Map<String, Object> sumProps = (Map<String, Object>) sum.getInputSchema().get("properties");
        assertNotNull(sumProps);
        assertTrue(sumProps.containsKey("path"));
        assertTrue(sumProps.containsKey("maxBullets"));
        assertNotNull(sum.getMessagesTemplate());
        assertFalse(sum.getMessagesTemplate().isEmpty());
        // check placeholders present in content
        boolean foundFileContentPlaceholder = sum.getMessagesTemplate().stream()
                .anyMatch(mt -> mt.getContent() != null && mt.getContent().contains("{{fileContent}}"));
        assertTrue(foundFileContentPlaceholder, "messagesTemplate must include {{fileContent}} placeholder");

        PromptDefinition first = all.get("fs.first_lines");
        assertEquals("fs.first_lines", first.getName());
        assertNotNull(first.getInputSchema());
        assertTrue(first.getInputSchema().containsKey("properties"));
        @SuppressWarnings("unchecked")
        Map<String, Object> firstProps = (Map<String, Object>) first.getInputSchema().get("properties");
        assertNotNull(firstProps);
        assertTrue(firstProps.containsKey("path"));
        assertTrue(firstProps.containsKey("lines"));
        assertNotNull(first.getMessagesTemplate());
        assertFalse(first.getMessagesTemplate().isEmpty());
        boolean foundLinesPlaceholder = first.getMessagesTemplate().stream()
                .anyMatch(mt -> mt.getContent() != null && mt.getContent().contains("{{lines}}"));
        assertTrue(foundLinesPlaceholder, "messagesTemplate must include {{lines}} placeholder");
    }
}