package de.ibikus.appa.charon.security;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * The scopes a client can ask for.
 *
 * @param all sorted: {@code mcp}, which stands for the connection itself, and the scopes of tools and resources
 */
public record McpScopes(List<String> all) {

	static final String BASE = "mcp";

	public static McpScopes of(Collection<String> required) {
		return new McpScopes(Stream.concat(Stream.of(BASE), required.stream()).distinct().sorted().toList());
	}
}
