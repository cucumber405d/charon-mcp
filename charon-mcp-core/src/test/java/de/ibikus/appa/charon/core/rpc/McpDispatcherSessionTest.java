package de.ibikus.appa.charon.core.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import de.ibikus.appa.charon.api.caller.Caller;
import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.core.handler.NotificationHandlers;
import de.ibikus.appa.charon.core.handler.SetLevelHandler;
import de.ibikus.appa.charon.core.session.McpSession;
import de.ibikus.appa.charon.core.session.SessionRegistry;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Messages during a request: progress, log and cancellation. */
class McpDispatcherSessionTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final ServerInfo INFO = new ServerInfo("charon", null, "1");

	private final McpSession session = new SessionRegistry(Duration.ofMinutes(1), 10, InstantSource.system())
			.create("2025-11-25", null, MAPPER.createObjectNode());
	private final List<ObjectNode> sent = new ArrayList<>();
	private Consumer<RequestContext> body = context -> {
	};
	private final McpDispatcher dispatcher = new McpDispatcher(List.of(new SetLevelHandler(), new McpMethodHandler() {
		@Override
		public String method() {
			return "work";
		}

		@Override
		public Object handle(ObjectNode params, RequestContext context) {
			body.accept(context);
			return Map.of();
		}
	}), List.of(NotificationHandlers.initialized(), NotificationHandlers.cancelled()), INFO, MAPPER);

	private Optional<ObjectNode> dispatch(String message) {
		return dispatcher.dispatch(MAPPER.readTree(message), RequestContext.of(Caller.UNRESTRICTED, session, sent::add));
	}

	private Optional<ObjectNode> work(String params) {
		return dispatch("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"work\",\"params\":" + params + "}");
	}

	@Test
	void progressCarriesTheTokenAndOnlyIncreases() {
		body = context -> {
			context.progress().report(1, 2.0, "one");
			context.progress().report(1, 2.0, "again");
			context.progress().report(2, null, null);
		};
		work("{\"_meta\":{\"progressToken\":5}}");

		assertThat(sent).extracting(ObjectNode::toString).containsExactly(
				"{\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\",\"params\":{\"progressToken\":5,\"progress\":1.0,\"total\":2.0,\"message\":\"one\"}}",
				"{\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\",\"params\":{\"progressToken\":5,\"progress\":2.0}}");
	}

	@Test
	void withoutTokenThereIsNoProgress() {
		body = context -> context.progress().report(1, null, null);
		work("{}");
		work("{\"_meta\":{\"progressToken\":[]}}");

		assertThat(sent).isEmpty();
	}

	@Test
	void logMessagesRespectTheLevelOfTheSession() {
		body = context -> {
			context.log(LogLevel.DEBUG, "t", "hidden");
			context.log(LogLevel.ERROR, "t", Map.of("a", 1));
		};
		work("{}");
		assertThat(sent).singleElement().satisfies(message -> {
			assertThat(message.at("/params/level").asString()).isEqualTo("error");
			assertThat(message.at("/params/data/a").asInt()).isEqualTo(1);
		});

		dispatch("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"logging/setLevel\",\"params\":{\"level\":\"emergency\"}}");
		work("{}");
		assertThat(sent).hasSize(1);
	}

	@Test
	void cancelledRequestGetsNoResponse() {
		body = context -> {
			dispatch("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":\"1\"}}");
			assertThat(context.cancellation().isCancelled()).as("another id").isFalse();
			dispatch("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":1}}");
			context.cancellation().throwIfCancelled();
		};

		assertThat(work("{}")).isEmpty();
		body = context -> {
		};
		assertThat(work("{}")).as("the id can be used again").isPresent();
	}

	@Test
	void idOfARunningRequestIsRefused() {
		body = context -> {
			body = inner -> {
				throw new AssertionError("must not run");
			};
			assertThat(work("{}").orElseThrow().at("/error/code").asInt()).isEqualTo(-32600);
		};

		assertThat(work("{}").orElseThrow().has("result")).isTrue();
	}

	@Test
	void malformedNotificationsAreIgnored() {
		assertThat(dispatch("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":[]}")).isEmpty();
		assertThat(dispatch("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\"}")).isEmpty();
	}
}
