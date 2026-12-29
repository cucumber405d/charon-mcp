package de.ibikus.mcpserver;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@SpringBootTest
class McpServerApplicationTests {

    private static Path tempPromptsDir;

    @BeforeAll
    static void setup() throws IOException {
        tempPromptsDir = Files.createTempDirectory("mcp-prompts-test-");
    }

    @AfterAll
    static void cleanup() throws IOException {
        if (tempPromptsDir != null && Files.exists(tempPromptsDir)) {
            Files.walk(tempPromptsDir)
                    .sorted((a, b) -> b.compareTo(a))
                    .forEach(p -> p.toFile().delete());
        }
    }

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        // Set the prompts.dir to temporary directory so PromptLoader can start during tests
        registry.add("mcp.sandbox.prompts.dir", () -> tempPromptsDir.toString());
    }

    @Test
    void contextLoads() {
    }

}