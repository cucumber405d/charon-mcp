package de.ibikus.appa.charon.testsupport;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.networknt.schema.Schema;

import de.ibikus.appa.charon.core.schema.JsonSchemas;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The official MCP JSON Schema of one protocol revision (copied from
 * github.com/modelcontextprotocol/modelcontextprotocol, {@code schema/<revision>/schema.json}).
 * Validates server messages against a definition such as {@code CallToolResult}.
 */
public final class McpSchema {

	// MAPPER must be initialised before the revision constants that use it
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	public static final McpSchema V2025_11_25 = new McpSchema("2025-11-25");
	public static final McpSchema V2026_07_28 = new McpSchema("2026-07-28");

	private final String revision;
	private final ObjectNode root;
	private final Map<String, Schema> compiled = new ConcurrentHashMap<>();

	private McpSchema(String revision) {
		this.revision = revision;
		String location = "/mcp-schema/" + revision + "/schema.json";
		try (InputStream in = McpSchema.class.getResourceAsStream(location)) {
			if (in == null) {
				throw new IllegalStateException("MCP schema not found on the test classpath: " + location);
			}
			this.root = (ObjectNode) MAPPER.readTree(in);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read MCP schema " + location, e);
		}
	}

	public String revision() {
		return revision;
	}

	/** @return violations of {@code json} against {@code #/$defs/<definition>}; empty if valid */
	public List<String> violations(String definition, JsonNode json) {
		Schema schema = compiled.computeIfAbsent(definition, def -> {
			if (!root.path("$defs").has(def)) {
				throw new IllegalArgumentException("No definition '" + def + "' in MCP schema " + revision);
			}
			ObjectNode wrapper = root.deepCopy();
			wrapper.put("$ref", "#/$defs/" + def);
			return JsonSchemas.compile(wrapper);
		});
		return JsonSchemas.violations(schema, json);
	}

	public List<String> violations(String definition, String json) {
		return violations(definition, MAPPER.readTree(json));
	}
}
