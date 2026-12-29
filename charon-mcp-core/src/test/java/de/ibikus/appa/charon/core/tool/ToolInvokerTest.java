package de.ibikus.appa.charon.core.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.error.ToolException;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.TestTools.Input;
import de.ibikus.appa.charon.core.TestTools.Output;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class ToolInvokerTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	record Amount(int value) {
	}

	private static CallToolResult invoke(String arguments, BiFunction<Input, ToolContext, ToolResult<Output>> body) {
		ToolRegistry registry = new ToolRegistry(List.of(TestTools.tool("t.echo", body)), name -> true,
				new JsonSchemaGenerator());
		return (CallToolResult) new ToolInvoker(registry, MAPPER, List.of()).invoke("t.echo",
				(ObjectNode) MAPPER.readTree(arguments), RequestContext.anonymous());
	}

	private static String text(CallToolResult result) {
		return ((Content.Text) result.content().getFirst()).text();
	}

	@Test
	void structuredResultIsAlsoSentAsJsonText() {
		CallToolResult result = invoke("{\"text\":\"hi\"}",
				(input, context) -> ToolResult.of(new Output(input.text(), 2, List.of("h", "i"))));

		assertThat(result.isError()).isFalse();
		assertThat(result.structuredContent().at("/text").asString()).isEqualTo("hi");
		assertThat(MAPPER.readTree(text(result))).isEqualTo(result.structuredContent());
	}

	@Test
	void ownContentReplacesTheJsonText() {
		CallToolResult result = invoke("{\"text\":\"hi\"}",
				(input, context) -> ToolResult.of(new Output("hi", 2, List.of()), Content.text("plain")));

		assertThat(text(result)).isEqualTo("plain");
		assertThat(result.structuredContent()).isNotNull();
	}

	@Test
	void invalidArgumentsNeverReachTheTool() {
		AtomicBoolean called = new AtomicBoolean();
		for (String arguments : List.of("{}", "{\"text\":1}", "{\"text\":\"a\",\"bogus\":1}", "{\"text\":\"a\",\"times\":9}")) {
			CallToolResult result = invoke(arguments, (input, context) -> {
				called.set(true);
				return null;
			});
			assertThat(result.isError()).as(arguments).isTrue();
			assertThat(text(result)).as(arguments).contains("Invalid arguments");
		}
		assertThat(called).isFalse();
	}

	@Test
	void toolExceptionReachesTheClient() {
		CallToolResult result = invoke("{\"text\":\"a\"}", (input, context) -> {
			throw new ToolException("try something else");
		});

		assertThat(result.isError()).isTrue();
		assertThat(text(result)).isEqualTo("try something else");
	}

	@Test
	void otherExceptionsAreReportedWithoutDetails() {
		CallToolResult result = invoke("{\"text\":\"a\"}", (input, context) -> {
			throw new IllegalStateException("/home/secret");
		});

		assertThat(result.isError()).isTrue();
		assertThat(text(result)).doesNotContain("secret");
	}

	@Test
	void missingStructuredResultIsAnInternalError() {
		CallToolResult result = invoke("{\"text\":\"a\"}",
				(input, context) -> new ToolResult<>(null, List.of(Content.text("x"))));

		assertThat(result.isError()).isTrue();
		assertThat(text(result)).contains("internal error");
	}

	@Test
	void valueOutOfRangeOfTheJavaTypeIsAnArgumentError() {
		ToolRegistry registry = new ToolRegistry(
				List.of(TestTools.create("t.amount", Amount.class, Void.class, (input, context) -> ToolResult.text("ok"))),
				name -> true, new JsonSchemaGenerator());
		ToolInvoker invoker = new ToolInvoker(registry, MAPPER, List.of());

		CallToolResult result = (CallToolResult) invoker.invoke("t.amount", MAPPER.createObjectNode().put("value", 99999999999L),
				RequestContext.anonymous());
		assertThat(result.isError()).isTrue();
		assertThat(text(result)).contains("Invalid arguments");

		CallToolResult valid = (CallToolResult) invoker.invoke("t.amount", MAPPER.createObjectNode().put("value", 1),
				RequestContext.anonymous());
		assertThat(valid.isError()).isFalse();
		assertThat(valid.structuredContent()).isNull();
	}

	@Test
	void unknownToolIsAProtocolError() {
		ToolRegistry registry = new ToolRegistry(List.of(), name -> true, new JsonSchemaGenerator());

		assertThatThrownBy(() -> new ToolInvoker(registry, MAPPER, List.of()).invoke("nope", MAPPER.createObjectNode(),
				RequestContext.anonymous())).isInstanceOf(McpException.class);
	}
}
