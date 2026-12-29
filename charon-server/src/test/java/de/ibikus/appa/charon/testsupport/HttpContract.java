package de.ibikus.appa.charon.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.networknt.schema.Schema;

import de.ibikus.appa.charon.core.schema.JsonSchemas;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Compares real requests and responses with {@code api-docs/openapi.yaml}: what the server does must be documented. */
public final class HttpContract {

	public static final ObjectNode DOCUMENT = load();

	private static final Map<String, Schema> COMPILED = new ConcurrentHashMap<>();

	private HttpContract() {
	}

	private static ObjectNode load() {
		try (InputStream in = HttpContract.class.getResourceAsStream("/api-docs/openapi.yaml")) {
			return (ObjectNode) new YAMLMapper().readTree(in);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static JsonNode operation(String method, String path) {
		JsonNode operation = DOCUMENT.path("paths").path(path).path(method.toLowerCase());
		assertThat(operation.isObject()).as("%s %s is documented", method, path).isTrue();
		return operation;
	}

	/** A request the server has accepted must be one the contract allows. */
	public static void checkRequest(String method, String path, JsonNode body) {
		JsonNode content = resolve(operation(method, path).path("requestBody")).at("/content/application~1json/schema");
		assertThat(violations(content, body)).as("request %s", body).isEmpty();
	}

	/**
	 * @param contentType {@code null} or empty for no body
	 * @param headers     names of the headers of the response
	 * @param messages    the body, or the data of each event; empty if it is not JSON
	 */
	public static void checkResponse(String method, String path, int status, String contentType, List<String> headers,
			List<JsonNode> messages) {
		String name = method + " " + path + " " + status;
		JsonNode response = resolve(operation(method, path).path("responses").path(Integer.toString(status)));
		assertThat(response.isObject()).as("%s is documented", name).isTrue();
		for (String header : List.of("Mcp-Session-Id", "WWW-Authenticate")) {
			if (headers.stream().anyMatch(header::equalsIgnoreCase)) {
				assertThat(response.path("headers").has(header)).as("%s: header %s is documented", name, header).isTrue();
			}
		}
		if (contentType == null || contentType.isEmpty()) {
			return;
		}
		JsonNode content = response.path("content").path(contentType.replaceFirst(";.*", ""));
		assertThat(content.isObject()).as("%s: %s is documented", name, contentType).isTrue();
		for (JsonNode message : messages) {
			assertThat(violations(content.path("schema"), message)).as("%s: %s", name, message).isEmpty();
		}
	}

	private static JsonNode resolve(JsonNode node) {
		return node.has("$ref") ? DOCUMENT.at(node.get("$ref").asString().substring(1)) : node;
	}

	private static List<String> violations(JsonNode schema, JsonNode data) {
		assertThat(schema.isObject()).isTrue();
		return JsonSchemas.violations(COMPILED.computeIfAbsent(schema.toString(), _ -> {
			ObjectNode root = schema.deepCopy().asObject();
			root.set("components", DOCUMENT.get("components"));
			return JsonSchemas.compile(root);
		}), data);
	}
}
