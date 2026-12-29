package de.ibikus.appa.charon.core.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.rpc.ClientInput;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.rpc.RequestMeta;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import de.ibikus.appa.charon.core.session.CancellationSource;
import de.ibikus.appa.charon.core.session.McpSession;
import de.ibikus.appa.charon.core.session.MessageSink;
import de.ibikus.appa.charon.core.session.SessionRegistry;
import de.ibikus.appa.charon.core.tool.CallToolResult;
import de.ibikus.appa.charon.core.tool.InputRequired;
import de.ibikus.appa.charon.core.tool.ToolInvoker;
import de.ibikus.appa.charon.core.tool.ToolOutcome;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class ApprovalInterceptorTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final String FORMS = "{\"elicitation\":{}}";

	private final List<String> ran = new ArrayList<>();
	private Instant now = Instant.EPOCH;
	private Duration timeout = Duration.ofMinutes(5);
	private ToolInvoker invoker;

	private ToolOutcome call(String arguments, RequestContext context) {
		if (invoker == null) {
			ToolRegistry registry = new ToolRegistry(
					List.of(TestTools.create("t.delete", TestTools.Input.class, Void.class, (input, _) -> {
						ran.add(input.text());
						return ToolResult.text("done");
					})), name -> true, new JsonSchemaGenerator());
			InstantSource clock = () -> now;
			invoker = new ToolInvoker(registry, MAPPER,
					List.of(new ApprovalInterceptor(registry, tool -> true, timeout, clock)));
		}
		return invoker.invoke("t.delete", (ObjectNode) MAPPER.readTree(arguments), context);
	}

	private static RequestContext modern(Caller caller, String capabilities) {
		return RequestContext.modern(caller,
				new RequestMeta("2026-07-28", (ObjectNode) MAPPER.readTree(capabilities), null), MessageSink.NONE,
				new CancellationSource());
	}

	private static RequestContext answer(Caller caller, String state, String action) {
		return modern(caller, FORMS).withInput(new ClientInput((ObjectNode) MAPPER.readTree(action == null ? "{}"
				: "{\"approval\":{\"action\":\"" + action + "\"}}"), state));
	}

	private String ask(String arguments, Caller caller) {
		return ((InputRequired) call(arguments, modern(caller, FORMS))).requestState();
	}

	private static String text(ToolOutcome outcome) {
		assertThat(((CallToolResult) outcome).isError()).isTrue();
		return MAPPER.valueToTree(outcome).at("/content/0/text").asString();
	}

	@Test
	void theToolRunsOnceAfterTheUserHasAgreed() {
		String state = ask("{\"text\":\"a\",\"times\":2}", Caller.UNRESTRICTED);
		assertThat(ran).isEmpty();

		// The order of the arguments may change on the way
		assertThat(call("{\"times\":2,\"text\":\"a\"}", answer(Caller.UNRESTRICTED, state, "accept")).label())
				.isEqualTo("ok");
		assertThat(ran).containsExactly("a");

		assertInvalid("{\"text\":\"a\",\"times\":2}", answer(Caller.UNRESTRICTED, state, "accept"));
		assertThat(ran).hasSize(1);
	}

	@Test
	void anApprovalIsValidOnlyForItsCallAndCallerAndTime() {
		Caller dante = TestTools.caller();
		assertInvalid("{\"text\":\"b\"}", answer(dante, ask("{\"text\":\"a\"}", dante), "accept"));
		assertInvalid("{\"text\":\"a\"}",
				answer(Caller.UNRESTRICTED, ask("{\"text\":\"a\"}", dante), "accept"));
		assertInvalid("{\"text\":\"a\"}", answer(dante, "invented", "accept"));

		String late = ask("{\"text\":\"a\"}", dante);
		now = now.plus(timeout);
		assertInvalid("{\"text\":\"a\"}", answer(dante, late, "accept"));
		assertThat(ran).isEmpty();
	}

	private void assertInvalid(String arguments, RequestContext context) {
		assertThatThrownBy(() -> call(arguments, context)).isInstanceOfSatisfying(McpException.class,
				e -> assertThat(e.code()).isEqualTo(McpException.INVALID_PARAMS));
	}

	@ParameterizedTest
	@CsvSource({ "decline,has declined it", "cancel,has not approved it", "nonsense,has not approved it" })
	void withoutAgreementTheToolDoesNotRun(String action, String reason) {
		String state = ask("{\"text\":\"a\"}", Caller.UNRESTRICTED);
		assertThat(text(call("{\"text\":\"a\"}", answer(Caller.UNRESTRICTED, state, action)))).contains(reason);
		assertThat(ran).isEmpty();
	}

	@Test
	void aMissingAnswerIsAskedForAgain() {
		String state = ask("{\"text\":\"a\"}", Caller.UNRESTRICTED);
		assertThat(call("{\"text\":\"a\"}", answer(Caller.UNRESTRICTED, state, null)))
				.isInstanceOfSatisfying(InputRequired.class, next -> assertThat(next.requestState()).isNotEqualTo(state));
		// An answer without the state proves nothing
		assertThat(call("{\"text\":\"a\"}", answer(Caller.UNRESTRICTED, null, "accept")))
				.isInstanceOf(InputRequired.class);
		assertThat(ran).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"elicitation\":{\"url\":{}}}", "{\"elicitation\":null}" })
	void aClientThatCannotAskIsRefused(String capabilities) {
		assertThatThrownBy(() -> call("{\"text\":\"a\"}", modern(Caller.UNRESTRICTED, capabilities)))
				.isInstanceOfSatisfying(McpException.class, e -> {
					assertThat(e.code()).isEqualTo(McpException.MISSING_CLIENT_CAPABILITY);
					assertThat(e.data()).isEqualTo(
							Map.of("requiredCapabilities", Map.of("elicitation", Map.of("form", Map.of()))));
				});
		assertThat(text(call("{\"text\":\"a\"}", inSession(capabilities, message -> {
		})))).contains("does not support elicitation");
		assertThat(ran).isEmpty();
	}

	@Test
	void nobodyIsAskedAboutArgumentsThatCannotWork() {
		assertThat(text(call("{\"text\":\"\"}", modern(Caller.UNRESTRICTED, FORMS)))).contains("text");
	}

	@Test
	void theQuestionShowsArgumentsThatPretendToBeSomethingElse() {
		InputRequired asked = (InputRequired) call(
				"{\"text\":\"a\\ntimes: 1\\u202Egpj\",\"times\":2}", modern(Caller.UNRESTRICTED, FORMS));
		assertThat(asked.inputRequests().get("approval").at("/params/message").asString())
				.isEqualTo("Allow the tool t.delete (Title of t.delete) to run?\ntext: \"a\\ntimes: 1\\u{202E}gpj\"\ntimes: 2");
		ObjectNode huge = MAPPER.createObjectNode().put("text", "x".repeat(10_100));
		assertThat(((InputRequired) call(huge.toString(), modern(Caller.UNRESTRICTED, FORMS))).inputRequests()
				.get("approval").at("/params/message").asString()).endsWith("… (102 more characters not shown)");
	}

	private McpSession session;

	private RequestContext inSession(String capabilities, MessageSink sink) {
		session = new SessionRegistry(Duration.ofMinutes(1), 10, InstantSource.system()).create("2025-11-25", null,
				(ObjectNode) MAPPER.readTree(capabilities));
		return RequestContext.of(Caller.UNRESTRICTED, session, sink);
	}

	@ParameterizedTest
	@CsvSource({ "accept,1", "decline,0" })
	void withASessionTheCallWaitsForTheAnswer(String action, int runs) {
		List<ObjectNode> sent = new ArrayList<>();
		call("{\"text\":\"a\"}", inSession(FORMS, message -> {
			sent.add(message);
			session.respond(MAPPER.createObjectNode().put("id", "unknown"));
			ObjectNode response = MAPPER.createObjectNode();
			response.set("id", message.get("id"));
			response.putObject("result").put("action", action);
			session.respond(response);
		}));
		assertThat(sent).singleElement()
				.satisfies(request -> assertThat(request.get("method").asString()).isEqualTo("elicitation/create"));
		assertThat(ran).hasSize(runs);
	}

	@Test
	void anErrorAndSilenceAreNoAgreement() {
		assertThat(text(call("{\"text\":\"a\"}", inSession(FORMS, message -> {
			ObjectNode response = MAPPER.createObjectNode();
			response.set("id", message.get("id"));
			response.putObject("error").put("code", -1);
			session.respond(response);
		})))).contains("not approved");

		invoker = null;
		timeout = Duration.ofMillis(50);
		List<String> methods = new ArrayList<>();
		assertThat(text(call("{\"text\":\"a\"}",
				inSession(FORMS, message -> methods.add(message.get("method").asString()))))).contains("not approved");
		assertThat(methods).containsExactly("elicitation/create", "notifications/cancelled");
		assertThat(ran).isEmpty();
	}
}
