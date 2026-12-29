package de.ibikus.appa.charon.capability;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.tool.ToolDefinition;
import de.ibikus.appa.charon.core.tool.ToolRegistry;

/** The promise of the SPI: a tool bean is published without any change to the server. */
@SpringBootTest(properties = { "mcp.tools.allowed=", "mcp.tools.denied=fs.delete_file" })
class CapabilityRegistrationTest {

	record Input() {
	}

	@TestConfiguration
	static class Capability {

		@Bean
		McpTool<Input, Void> extraTool() {
			return new McpTool<>() {
				@Override
				public ToolDescriptor descriptor() {
					return new ToolDescriptor("extra.tool", "Extra", "A tool of another module", RiskLevel.READ);
				}

				@Override
				public Class<Input> inputType() {
					return Input.class;
				}

				@Override
				public Class<Void> outputType() {
					return Void.class;
				}

				@Override
				public ToolResult<Void> call(Input input, ToolContext context) {
					return ToolResult.text("extra");
				}
			};
		}
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) throws Exception {
		Path prompts = Files.createTempDirectory("mcp-prompts-capability-");
		registry.add("mcp.sandbox.prompts.dir", prompts::toString);
	}

	@Autowired
	private ToolRegistry registry;

	@Test
	void toolBeansAreRegisteredAndFilteredByThePolicy() {
		List<String> names = registry.definitions().stream().map(ToolDefinition::name).toList();

		assertThat(names).containsExactly("extra.tool", "fs.create_file", "fs.list_files", "fs.list_resources",
				"fs.read_file", "fs.write_file", "ping");
	}
}
