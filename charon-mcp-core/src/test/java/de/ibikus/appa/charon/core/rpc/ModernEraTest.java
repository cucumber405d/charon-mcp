package de.ibikus.appa.charon.core.rpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.handler.DiscoverHandler;
import de.ibikus.appa.charon.core.handler.ListenHandler;
import de.ibikus.appa.charon.core.handler.PingHandler;
import de.ibikus.appa.charon.core.handler.ResourcesReadHandler;
import de.ibikus.appa.charon.core.handler.ServerDescription;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.session.CancellationSource;
import de.ibikus.appa.charon.core.session.MessageSink;
import de.ibikus.appa.charon.core.subscription.Subscription;
import de.ibikus.appa.charon.core.subscription.SubscriptionRegistry;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class ModernEraTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final ServerInfo INFO = new ServerInfo("charon", null, "1");
	private static final String META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
			+ "\"io.modelcontextprotocol/clientCapabilities\":{}}";

	private final ResourceRegistry resources = new ResourceRegistry(
			List.of(provider("watched://", true, Set.of()), provider("fixed://", false, Set.of()),
					provider("secret://", true, Set.of("x:read"))));
	private final PromptRegistry prompts = new PromptRegistry(List.of());
	private final SubscriptionRegistry subscriptions = new SubscriptionRegistry(1);
	private final McpDispatcher dispatcher = new McpDispatcher(
			List.of(new DiscoverHandler(ServerDescription.of(INFO, null, resources, prompts, false)), new PingHandler(),
					new ResourcesReadHandler(resources), new ListenHandler(subscriptions, resources, prompts)),
			List.of(), INFO, MAPPER);
	private final BlockingQueue<ObjectNode> sent = new LinkedBlockingQueue<>();
	private final CancellationSource cancellation = new CancellationSource();

	private static ResourceProvider provider(String prefix, boolean reportsChanges, Set<String> scopes) {
		return new ResourceProvider() {
			@Override
			public String uriPrefix() {
				return prefix;
			}

			@Override
			public Set<String> requiredScopes() {
				return scopes;
			}

			@Override
			public List<ResourceDescriptor> list() {
				return List.of();
			}

			@Override
			public List<ResourceContents> read(String uri) {
				throw McpException.resourceNotFound(uri);
			}

			@Override
			public boolean reportsChanges() {
				return reportsChanges;
			}
		};
	}

	private Optional<ObjectNode> dispatch(String method, String params, Caller caller, MessageSink sink) {
		JsonNode message = MAPPER.readTree("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"" + method + "\",\"params\":{"
				+ (params.isEmpty() ? "" : params + ",") + META + "}}");
		return dispatcher.dispatch(message,
				RequestContext.modern(caller, RequestMeta.of(message), sink, cancellation));
	}

	private ObjectNode dispatch(String method, String params) {
		return dispatch(method, params, Caller.UNRESTRICTED, sent::add).orElseThrow();
	}

	private CompletableFuture<Optional<ObjectNode>> listen(String filter) {
		return CompletableFuture.supplyAsync(() -> dispatch("subscriptions/listen", "\"notifications\":" + filter,
				Caller.UNRESTRICTED, sent::add));
	}

	private JsonNode nextSent() throws InterruptedException {
		return sent.poll(5, TimeUnit.SECONDS);
	}

	@Test
	void resultsNameTheirTypeTheServerAndTheirLifetime() {
		JsonNode result = dispatch("server/discover", "").get("result");

		assertThat(result.at("/resultType").asString()).isEqualTo("complete");
		assertThat(result.at("/_meta/io.modelcontextprotocol~1serverInfo/name").asString()).isEqualTo("charon");
		assertThat(result.at("/ttlMs").asLong()).isEqualTo(Duration.ofMinutes(5).toMillis());
		assertThat(result.at("/cacheScope").asString()).isEqualTo("private");
		assertThat(result.at("/supportedVersions/0").asString()).isEqualTo("2026-07-28");
	}

	@Test
	void methodsExistOnlyInTheirEra() {
		assertThat(dispatch("ping", "").at("/error/code").asInt()).isEqualTo(McpException.METHOD_NOT_FOUND);
		JsonNode legacy = dispatcher.dispatch(
				MAPPER.readTree("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"server/discover\"}"), RequestContext.anonymous())
				.orElseThrow();
		assertThat(legacy.at("/error/code").asInt()).isEqualTo(McpException.METHOD_NOT_FOUND);
	}

	@Test
	void aMissingResourceIsAnInvalidParameter() {
		JsonNode error = dispatch("resources/read", "\"uri\":\"fixed://x\"").get("error");
		assertThat(error.get("code").asInt()).isEqualTo(McpException.INVALID_PARAMS);
		assertThat(error.at("/data/uri").asString()).isEqualTo("fixed://x");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"params\":{\"_meta\":{}}}", "{\"params\":{\"_meta\":[]}}",
			"{\"params\":{\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\"}}}",
			"{\"params\":{\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\",\"io.modelcontextprotocol/clientCapabilities\":1}}}",
			"{\"params\":{\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\",\"io.modelcontextprotocol/clientCapabilities\":{},\"io.modelcontextprotocol/logLevel\":\"loud\"}}}" })
	void incompleteMetadataIsRefused(String message) {
		assertThatThrownBy(() -> RequestMeta.of(MAPPER.readTree(message))).isInstanceOfSatisfying(McpException.class,
				e -> assertThat(e.code()).isEqualTo(McpException.INVALID_PARAMS));
	}

	@Test
	void onlyRevisionsWithoutSessionAreServed() {
		assertThatThrownBy(() -> new RequestMeta("2025-11-25", MAPPER.createObjectNode(), null).requireSupportedVersion())
				.isInstanceOfSatisfying(McpException.class, e -> {
					assertThat(e.code()).isEqualTo(McpException.UNSUPPORTED_PROTOCOL_VERSION);
					assertThat(e.data()).containsEntry("requested", "2025-11-25").containsKey("supported");
				});
	}

	@Test
	void logMessagesNeedALevel() {
		context(null).log(LogLevel.EMERGENCY, "x", "no");
		context(LogLevel.WARNING).log(LogLevel.INFO, "x", "no");
		context(LogLevel.WARNING).log(LogLevel.WARNING, "x", "yes");
		assertThat(sent).singleElement().satisfies(message -> assertThat(message.at("/params/data").asString())
				.isEqualTo("yes"));
	}

	private RequestContext context(LogLevel level) {
		return RequestContext.modern(Caller.UNRESTRICTED, new RequestMeta("2026-07-28", MAPPER.createObjectNode(), level),
				sent::add, cancellation);
	}

	@Test
	void aSubscriptionReportsWhatWasAskedForUntilTheServerStops() throws Exception {
		var response = listen("{\"promptsListChanged\":true,\"resourcesListChanged\":true,"
				+ "\"resourceSubscriptions\":[\"watched://a\",\"fixed://b\"]}");
		assertThat(nextSent().get("params")).isEqualTo(MAPPER.readTree(
				"{\"notifications\":{\"resourcesListChanged\":true,\"resourceSubscriptions\":[\"watched://a\"]},"
						+ "\"_meta\":{\"io.modelcontextprotocol/subscriptionId\":\"a\"}}"));

		subscriptions.promptsChanged();
		subscriptions.resourceUpdated("watched://other");
		subscriptions.resourceUpdated("watched://a");
		assertThat(nextSent().at("/params/uri").asString()).isEqualTo("watched://a");
		subscriptions.resourcesChanged();
		assertThat(nextSent().get("method").asString()).isEqualTo("notifications/resources/list_changed");

		assertThat(listen("{}").get(5, TimeUnit.SECONDS).orElseThrow().at("/error/message").asString())
				.isEqualTo("Too many open subscriptions");

		subscriptions.closeAll();
		JsonNode result = response.get(5, TimeUnit.SECONDS).orElseThrow().get("result");
		assertThat(result.at("/_meta/io.modelcontextprotocol~1subscriptionId").asString()).isEqualTo("a");
		assertThat(result.at("/resultType").asString()).isEqualTo("complete");
	}

	@Test
	void aClosedConnectionEndsTheSubscription() throws Exception {
		var response = listen("{}");
		nextSent();
		cancellation.cancel();
		assertThat(response.get(5, TimeUnit.SECONDS)).isEmpty();
		subscriptions.open(new Subscription.Filter(false, false, Map.of()));
	}

	@Test
	void aSubscriptionNeedsAFilterAStreamAndTheScopes() {
		assertThat(dispatch("subscriptions/listen", "").at("/error/message").asString()).contains("notifications");
		assertThat(dispatch("subscriptions/listen", "\"notifications\":{\"promptsListChanged\":1}")
				.at("/error/message").asString()).contains("boolean");
		assertThat(dispatch("subscriptions/listen", "\"notifications\":{\"resourceSubscriptions\":[1]}")
				.at("/error/message").asString()).contains("list of strings");
		assertThat(dispatch("subscriptions/listen", "\"notifications\":{}", Caller.UNRESTRICTED, MessageSink.NONE)
				.orElseThrow().at("/error/message").asString()).contains("text/event-stream");
		assertThat(dispatch("subscriptions/listen", "\"notifications\":{\"resourceSubscriptions\":[\"secret://a\"]}",
				TestTools.caller("other"), sent::add).orElseThrow().at("/error/code").asInt())
				.isEqualTo(McpException.INSUFFICIENT_SCOPE);
	}
}
