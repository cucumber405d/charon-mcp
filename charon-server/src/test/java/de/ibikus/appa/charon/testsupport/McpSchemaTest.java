package de.ibikus.appa.charon.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The schema harness must reject invalid messages, otherwise the contract tests prove nothing. */
class McpSchemaTest {

	private final McpSchema schema = McpSchema.V2025_11_25;

	@Test
	void acceptsValidCallToolResult() {
		assertThat(schema.violations("CallToolResult",
				"{\"content\":[{\"type\":\"text\",\"text\":\"hi\"}],\"isError\":false}")).isEmpty();
	}

	@Test
	void rejectsCallToolResultWithoutContent() {
		assertThat(schema.violations("CallToolResult", "{\"isError\":false}")).isNotEmpty();
	}

	@Test
	void rejectsUnknownContentType() {
		assertThat(schema.violations("CallToolResult",
				"{\"content\":[{\"type\":\"video\",\"text\":\"hi\"}]}")).isNotEmpty();
	}

	@Test
	void rejectsSystemRoleAndStringContentInPrompts() {
		assertThat(schema.violations("GetPromptResult",
				"{\"messages\":[{\"role\":\"system\",\"content\":\"You are...\"}]}")).isNotEmpty();
	}

	@Test
	void rejectsErrorWithoutCode() {
		assertThat(schema.violations("JSONRPCErrorResponse",
				"{\"jsonrpc\":\"2.0\",\"id\":1,\"error\":{\"message\":\"x\"}}")).isNotEmpty();
	}

	@Test
	void unknownDefinitionIsAnError() {
		assertThatThrownBy(() -> schema.violations("NoSuchThing", "{}")).isInstanceOf(IllegalArgumentException.class);
	}
}
