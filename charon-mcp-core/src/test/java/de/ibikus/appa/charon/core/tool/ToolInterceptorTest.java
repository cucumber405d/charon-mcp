package de.ibikus.appa.charon.core.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.error.ToolException;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import de.ibikus.appa.charon.core.session.MessageSink;
import tools.jackson.databind.json.JsonMapper;

class ToolInterceptorTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final List<String> events = new ArrayList<>();
	private final Logger audit = (Logger) LoggerFactory.getLogger("charon.audit");
	private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

	@BeforeEach
	void recordAudit() {
		appender.start();
		audit.addAppender(appender);
	}

	@AfterEach
	void stopRecording() {
		audit.detachAppender(appender);
	}

	/** Echoes the text, fails for "boom"; needs the scopes a:read and b:read. */
	private McpTool<TestTools.Input, Void> tool() {
		McpTool<TestTools.Input, Void> plain = TestTools.create("t.echo", TestTools.Input.class, Void.class,
				(input, context) -> {
					events.add("tool");
					if (input.text().equals("boom")) {
						throw new ToolException("failed");
					}
					return ToolResult.text(input.text());
				});
		return new McpTool<>() {
			@Override
			public ToolDescriptor descriptor() {
				return plain.descriptor().requiring("b:read", "a:read");
			}

			@Override
			public Class<TestTools.Input> inputType() {
				return plain.inputType();
			}

			@Override
			public Class<Void> outputType() {
				return plain.outputType();
			}

			@Override
			public ToolResult<Void> call(TestTools.Input input, ToolContext context) {
				return plain.call(input, context);
			}
		};
	}

	private CallToolResult invoke(String text, Caller caller, ToolInterceptor... interceptors) {
		ToolRegistry registry = new ToolRegistry(List.of(tool()), name -> true, new JsonSchemaGenerator());
		return new ToolInvoker(registry, MAPPER, List.of(interceptors)).invoke("t.echo",
				MAPPER.createObjectNode().put("text", text), RequestContext.of(caller, null, MessageSink.NONE));
	}

	private ToolInterceptor recording(String name) {
		return (call, chain) -> {
			events.add(name + " before " + call.tool().name());
			CallToolResult result = chain.proceed(call);
			events.add(name + " after, error=" + result.isError());
			return result;
		};
	}

	@Test
	void interceptorsWrapTheCallInTheirOrderAndSeeFailuresAsResults() {
		invoke("boom", Caller.UNRESTRICTED, recording("outer"), recording("inner"));

		assertThat(events).containsExactly("outer before t.echo", "inner before t.echo", "tool",
				"inner after, error=true", "outer after, error=true");
	}

	@Test
	void anInterceptorCanAnswerInsteadOfTheTool() {
		CallToolResult result = invoke("hi", Caller.UNRESTRICTED,
				(call, chain) -> CallToolResult.error("not now"));

		assertThat(result.isError()).isTrue();
		assertThat(events).isEmpty();
	}

	@Test
	void theCallerNeedsAllScopes() {
		assertThat(invoke("hi", TestTools.caller("a:read", "b:read"), new ScopeInterceptor()).isError()).isFalse();

		events.clear();
		assertThatThrownBy(() -> invoke("hi", TestTools.caller("a:read"), new ScopeInterceptor()))
				.isInstanceOfSatisfying(McpException.class, e -> {
					assertThat(e.code()).isEqualTo(McpException.INSUFFICIENT_SCOPE);
					assertThat(e.data()).isEqualTo(Map.of("requiredScopes", List.of("a:read", "b:read")));
				});
		assertThat(events).isEmpty();
	}

	@Test
	void auditNamesCallerAndOutcomeButNoArguments() {
		Caller dante = TestTools.caller("a:read", "b:read");
		invoke("private text", dante, new AuditInterceptor(), new ScopeInterceptor());
		invoke("boom", Caller.UNRESTRICTED, new AuditInterceptor(), new ScopeInterceptor());
		assertThatThrownBy(() -> invoke("hi", TestTools.caller(), new AuditInterceptor(), new ScopeInterceptor()))
				.isInstanceOf(McpException.class);

		assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
				.satisfiesExactly(
						line -> assertThat(line).startsWith("tool=t.echo risk=READ caller=dante outcome=ok")
								.doesNotContain("private"),
						line -> assertThat(line).startsWith("tool=t.echo risk=READ caller=- outcome=error"),
						line -> assertThat(line).startsWith("tool=t.echo risk=READ caller=dante outcome=denied"));
	}
}
