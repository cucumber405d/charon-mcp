package de.ibikus.appa.charon.core.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;

class ToolRegistryTest {

	private static ToolRegistry registry(Predicate<String> policy, String... names) {
		List<McpTool<TestTools.Input, TestTools.Output>> tools = Stream.of(names)
				.map(name -> TestTools.tool(name, (input, context) -> null)).toList();
		return new ToolRegistry(tools, policy, new JsonSchemaGenerator());
	}

	@Test
	void listsAllowedToolsSortedWithSchemas() {
		ToolRegistry registry = registry(name -> !name.equals("t.denied"), "t.b", "t.denied", "t.a");

		assertThat(registry.definitions()).extracting(ToolDefinition::name).containsExactly("t.a", "t.b");
		assertThat(registry.definitions()).allSatisfy(definition -> {
			assertThat(definition.inputSchema().at("/properties/text").isMissingNode()).isFalse();
			assertThat(definition.outputSchema().at("/properties/length").isMissingNode()).isFalse();
			assertThat(definition.annotations().readOnlyHint()).isTrue();
		});
	}

	@Test
	void unknownAndDeniedToolsAreInvalidParams() {
		ToolRegistry registry = registry(name -> false, "t.a");

		assertThatThrownBy(() -> registry.require("t.x")).isInstanceOf(McpException.class)
				.hasMessageContaining("Unknown tool");
		assertThatThrownBy(() -> registry.require("t.a")).isInstanceOf(McpException.class)
				.hasMessageContaining("denied by policy");
	}

	@Test
	void duplicateAndInvalidNamesStopTheStart() {
		assertThatThrownBy(() -> registry(name -> true, "t.a", "t.a")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Duplicate tool name detected");
		assertThatThrownBy(() -> registry(name -> true, "with space")).isInstanceOf(IllegalStateException.class);
	}
}
