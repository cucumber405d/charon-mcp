package de.ibikus.appa.charon.core.rpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import de.ibikus.appa.charon.api.error.McpException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class McpDispatcherTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final ServerInfo INFO = new ServerInfo("charon", null, "1");

	private final AtomicInteger calls = new AtomicInteger();
	private final McpDispatcher dispatcher = new McpDispatcher(List.of(
			handler("echo", params -> {
				calls.incrementAndGet();
				return params;
			}),
			handler("missing", params -> {
				throw McpException.resourceNotFound("x://y");
			}),
			handler("broken", params -> {
				throw new IllegalStateException("/home/secret");
			})), List.of(), INFO, MAPPER);

	private interface Body {
		Object apply(ObjectNode params);
	}

	private static McpMethodHandler handler(String method, Body body) {
		return new McpMethodHandler() {
			@Override
			public String method() {
				return method;
			}

			@Override
			public Object handle(ObjectNode params, RequestContext context) {
				return body.apply(params);
			}
		};
	}

	private JsonNode dispatch(String message) {
		return dispatcher.dispatch(MAPPER.readTree(message), RequestContext.anonymous()).orElse(null);
	}

	@ParameterizedTest
	@ValueSource(strings = { "7", "\"7\"", "9007199254740993" })
	void idIsReturnedUnchanged(String id) {
		JsonNode response = dispatch("{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"echo\",\"params\":{\"a\":1}}");

		assertThat(response.get("id").toString()).isEqualTo(id);
		assertThat(response.at("/result/a").asInt()).isEqualTo(1);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"[]                                                          | -32600",
			"{\"id\":1,\"method\":\"echo\"}                              | -32600",
			"{\"jsonrpc\":\"1.0\",\"id\":1,\"method\":\"echo\"}          | -32600",
			"{\"jsonrpc\":\"2.0\",\"id\":1}                              | -32600",
			"{\"jsonrpc\":\"2.0\",\"id\":null,\"method\":\"echo\"}       | -32600",
			"{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"nope\"}          | -32601",
			"{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"echo\",\"params\":[]} | -32602",
			"{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"missing\"}       | -32002",
			"{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"broken\"}        | -32603" })
	void errorCodes(String message, int code) {
		JsonNode response = dispatch(message);

		assertThat(response.at("/error/code").asInt()).isEqualTo(code);
		assertThat(response.has("result")).isFalse();
		assertThat(response.toString()).doesNotContain("secret");
		assertThat(calls).hasValue(0);
	}

	@Test
	void errorDataIsPassedOn() {
		assertThat(dispatch("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"missing\"}").at("/error/data/uri").asString())
				.isEqualTo("x://y");
	}

	/** A request method sent without id must not run: the client would never learn the outcome. */
	@ParameterizedTest
	@ValueSource(strings = { "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}",
			"{\"jsonrpc\":\"2.0\",\"method\":\"echo\"}", "{\"jsonrpc\":\"2.0\",\"id\":3,\"result\":{}}" })
	void notificationsAndResponsesAreNotAnswered(String message) {
		assertThat(dispatch(message)).isNull();
		assertThat(calls).hasValue(0);
	}

	@Test
	void duplicateMethodStopsTheStart() {
		McpMethodHandler handler = handler("a", params -> Map.of());

		assertThatThrownBy(() -> new McpDispatcher(List.of(handler, handler), List.of(), INFO, MAPPER))
				.isInstanceOf(IllegalStateException.class);
	}
}
