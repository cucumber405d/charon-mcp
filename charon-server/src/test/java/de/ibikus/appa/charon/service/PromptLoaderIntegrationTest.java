package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.config.PromptProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

public class PromptLoaderIntegrationTest {

    @TempDir
    Path tempDir;

    private Path write(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    @Test
    public void periodicReload_picksUpNewFilesAndUpdates() throws Exception {
        PromptProperties props = new PromptProperties();
        props.setDir(tempDir.toString());
        props.setFailFast(false);
        props.setReload(true);
        props.setReloadIntervalSeconds(1);

        PromptLoader loader = new PromptLoader(props);
        // call lifecycle init to start periodic reload
        loader.init();

        try {
            // initially empty
            assertTrue(loader.getAll().isEmpty());

            // create a prompt file
            String yaml = "name: ping\ninputSchema:\n  type: object\nmessagesTemplate:\n  - role: system\n    content: 'v1'\n";
            write("ping.yml", yaml);

            // wait up to 5 seconds for loader to pick it up
            Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
            while (Instant.now().isBefore(deadline)) {
                if (loader.getByName("ping") != null) break;
                Thread.sleep(200);
            }

            assertNotNull(loader.getByName("ping"));
            assertEquals("v1", loader.getByName("ping").getMessagesTemplate().get(0).getContent());

            // update file content to v2
            String yaml2 = "name: ping\ninputSchema:\n  type: object\nmessagesTemplate:\n  - role: system\n    content: 'v2'\n";
            write("ping.yml", yaml2);

            // wait for update
            deadline = Instant.now().plus(Duration.ofSeconds(5));
            while (Instant.now().isBefore(deadline)) {
                String v = loader.getByName("ping").getMessagesTemplate().get(0).getContent();
                if ("v2".equals(v)) break;
                Thread.sleep(200);
            }

            assertEquals("v2", loader.getByName("ping").getMessagesTemplate().get(0).getContent());
        } finally {
            // stop scheduler
            loader.shutdown();
        }
    }
}
