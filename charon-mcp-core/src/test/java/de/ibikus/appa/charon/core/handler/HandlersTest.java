package de.ibikus.appa.charon.core.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.prompt.PromptArgument;
import de.ibikus.appa.charon.api.prompt.PromptDescriptor;
import de.ibikus.appa.charon.api.prompt.PromptMessage;
import de.ibikus.appa.charon.api.prompt.PromptProvider;
import de.ibikus.appa.charon.core.TestTools;
import de.ibikus.appa.charon.core.rpc.ServerInfo;
import de.ibikus.appa.charon.core.session.MessageSink;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.prompt.PromptResult;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.core.page.Paginator;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Resource, prompt and initialize handlers with providers written directly against the SPI. */
class HandlersTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static ResourceProvider provider(String prefix) {
		return new ResourceProvider() {
			@Override
			public String uriPrefix() {
				return prefix;
			}

			@Override
			public List<ResourceDescriptor> list() {
				return List.of(new ResourceDescriptor(prefix + "b", "b", null, null, null, null),
						new ResourceDescriptor(prefix + "a", "a", null, null, null, 3L));
			}

			@Override
			public List<ResourceContents> read(String uri) {
				return List.of(ResourceContents.blob(uri, "application/octet-stream", new byte[] { 1, 2, 3 }));
			}
		};
	}

	private static PromptProvider prompts(String text) {
		return new PromptProvider() {
			@Override
			public List<PromptDescriptor> list() {
				return List.of(new PromptDescriptor("p", null, text, List.of(new PromptArgument("who", null, true))));
			}

			@Override
			public Optional<PromptResult> get(String name, Map<String, String> arguments, Caller caller) {
				return name.equals("p")
						? Optional.of(new PromptResult(null, List.of(
								new PromptMessage(PromptMessage.Role.USER, Content.text(text + arguments.get("who"))))))
						: Optional.empty();
			}
		};
	}

	private static JsonNode call(McpMethodHandler handler, String params) {
		return MAPPER.valueToTree(handler.handle((ObjectNode) MAPPER.readTree(params), RequestContext.anonymous()));
	}

	@Test
	void resourcesAreListedAcrossProvidersPageByPage() {
		ResourceRegistry registry = new ResourceRegistry(List.of(provider("y://"), provider("x://")));
		McpMethodHandler handler = ListHandler.resources(registry, new Paginator(3));

		JsonNode first = call(handler, "{}");
		assertThat(first.at("/resources").findValuesAsString("uri")).containsExactly("x://a", "x://b", "y://a");
		assertThat(first.at("/resources/1").has("size")).isFalse();

		JsonNode second = call(handler, "{\"cursor\":\"" + first.get("nextCursor").asString() + "\"}");
		assertThat(second.at("/resources").findValuesAsString("uri")).containsExactly("y://b");
		assertThat(second.has("nextCursor")).isFalse();
	}

	@Test
	void readIsRoutedByPrefix() {
		ResourcesReadHandler handler = new ResourcesReadHandler(new ResourceRegistry(List.of(provider("x://"))));

		assertThat(call(handler, "{\"uri\":\"x://a\"}").at("/contents/0/blob").asString()).isEqualTo("AQID");
		assertThatThrownBy(() -> call(handler, "{\"uri\":\"z://a\"}"))
				.isInstanceOfSatisfying(McpException.class, e -> assertThat(e.code()).isEqualTo(-32002));
		assertThatThrownBy(() -> call(handler, "{\"uri\":5}"))
				.isInstanceOfSatisfying(McpException.class, e -> assertThat(e.code()).isEqualTo(-32602));
	}

	@Test
	void withoutTheScopeResourcesAreNeitherListedNorReadNorCompleted() {
		ResourceRegistry registry = new ResourceRegistry(List.of(provider("open://"), scoped(provider("x://"))));
		CompletionProvider completion = new CompletionProvider() {
			@Override
			public List<String> complete(CompletionRequest request) {
				return List.of("secret name");
			}

			@Override
			public Set<String> requiredScopes() {
				return Set.of("x:read");
			}
		};
		CompleteHandler complete = new CompleteHandler(List.of(completion),
				new PromptRegistry(List.of(prompts(""))), registry);
		String request = "{\"ref\":{\"type\":\"ref/prompt\",\"name\":\"p\"},\"argument\":{\"name\":\"a\",\"value\":\"\"}}";
		RequestContext without = RequestContext.of(TestTools.caller("other"), null, MessageSink.NONE);
		RequestContext with = RequestContext.of(TestTools.caller("x:read"), null, MessageSink.NONE);

		assertThat(registry.scopes()).containsExactly("x:read");
		assertThat(registry.list(without)).extracting(ResourceDescriptor::uri).containsExactly("open://b", "open://a");
		assertThat(registry.list(with)).hasSize(4);
		assertThatThrownBy(() -> registry.read("x://a", without)).isInstanceOfSatisfying(McpException.class,
				e -> assertThat(e.code()).isEqualTo(McpException.INSUFFICIENT_SCOPE));
		assertThat(registry.read("x://a", with)).hasSize(1);
		assertThat(MAPPER.valueToTree(complete.handle((ObjectNode) MAPPER.readTree(request), without))
				.at("/completion/total").asInt()).isZero();
		assertThat(MAPPER.valueToTree(complete.handle((ObjectNode) MAPPER.readTree(request), with))
				.at("/completion/total").asInt()).isEqualTo(1);
	}

	private static ResourceProvider scoped(ResourceProvider provider) {
		return new ResourceProvider() {
			@Override
			public String uriPrefix() {
				return provider.uriPrefix();
			}

			@Override
			public Set<String> requiredScopes() {
				return Set.of("x:read");
			}

			@Override
			public List<ResourceDescriptor> list() {
				return provider.list();
			}

			@Override
			public List<ResourceContents> read(String uri) {
				return provider.read(uri);
			}
		};
	}

	@Test
	void overlappingPrefixesStopTheStart() {
		assertThatThrownBy(() -> new ResourceRegistry(List.of(provider("x://"), provider("x://a/"))))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void promptArgumentsAreStringsAndTheFirstProviderWins() {
		PromptRegistry registry = new PromptRegistry(List.of(prompts("one "), prompts("two ")));
		PromptsGetHandler handler = new PromptsGetHandler(registry);

		assertThat(registry.list()).extracting(PromptDescriptor::description).containsExactly("one ");
		JsonNode message = call(handler, "{\"name\":\"p\",\"arguments\":{\"who\":5}}").at("/messages/0");
		assertThat(message.toString())
				.isEqualTo("{\"role\":\"user\",\"content\":{\"type\":\"text\",\"text\":\"one 5\"}}");
		assertThatThrownBy(() -> call(handler, "{\"name\":\"p\",\"arguments\":{\"who\":[]}}"))
				.isInstanceOf(McpException.class);
		assertThatThrownBy(() -> call(handler, "{\"name\":\"q\"}")).isInstanceOf(McpException.class)
				.hasMessageContaining("Unknown prompt");
	}

	@Test
	void initializeAnnouncesOnlyWhatExists() {
		var info = new ServerInfo("charon", "Charon", "1");
		JsonNode empty = call(new InitializeHandler(ServerDescription.of(info, null, new ResourceRegistry(List.of()),
				new PromptRegistry(List.of()), false)), "{\"protocolVersion\":\"2025-06-18\"}");
		JsonNode full = call(new InitializeHandler(ServerDescription.of(info, "Read first", new ResourceRegistry(List.of(provider("x://"))),
				new PromptRegistry(List.of(prompts(""))), true)), "{\"protocolVersion\":\"1999-01-01\"}");

		assertThat(empty.get("capabilities").propertyNames()).containsExactly("logging", "tools");
		assertThat(empty.at("/protocolVersion").asString()).isEqualTo("2025-06-18");
		assertThat(empty.has("instructions")).isFalse();
		assertThat(full.get("capabilities").propertyNames()).containsExactly("logging", "tools", "resources",
				"prompts", "completions");
		assertThat(full.at("/instructions").asString()).isEqualTo("Read first");
		assertThat(full.at("/protocolVersion").asString()).isEqualTo("2025-11-25");
	}

	@Test
	void completionsAreCollectedAndLimited() {
		PromptRegistry prompts = new PromptRegistry(List.of(prompts("")));
		CompleteHandler handler = new CompleteHandler(
				List.of(request -> List.of(request.value() + request.context().get("x")),
						request -> IntStream.range(0, 150).mapToObj(i -> "v" + i).toList()),
				prompts, new ResourceRegistry(List.of()));

		JsonNode completion = call(handler, """
				{"ref":{"type":"ref/prompt","name":"p"},"argument":{"name":"who","value":"a"},
				 "context":{"arguments":{"x":"b"}}}""").get("completion");
		assertThat(completion.at("/values/0").asString()).isEqualTo("ab");
		assertThat(completion.get("values")).hasSize(100);
		assertThat(completion.get("total").asInt()).isEqualTo(151);
		assertThat(completion.get("hasMore").asBoolean()).isTrue();

		for (String invalid : List.of("{}", "{\"ref\":{\"type\":\"ref/prompt\",\"name\":\"q\"},\"argument\":{\"name\":\"a\",\"value\":\"\"}}",
				"{\"ref\":{\"type\":\"ref/resource\",\"uri\":\"q\"},\"argument\":{\"name\":\"a\",\"value\":\"\"}}",
				"{\"ref\":{\"type\":\"ref/prompt\",\"name\":\"p\"},\"argument\":{\"name\":\"a\"}}")) {
			assertThatThrownBy(() -> call(handler, invalid)).as(invalid).isInstanceOf(McpException.class);
		}
	}
}
