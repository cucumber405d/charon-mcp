package de.ibikus.appa.charon.security;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ibikus.appa.charon.transport.http.HttpTransportProperties;

/** Tells clients where to get a token for {@code /mcp} (RFC 9728). */
@RestController
public class ProtectedResourceMetadata {

	static final String PATH = "/.well-known/oauth-protected-resource";

	private final HttpTransportProperties http;
	private final McpScopes scopes;

	ProtectedResourceMetadata(HttpTransportProperties http, McpScopes scopes) {
		this.http = http;
		this.scopes = scopes;
	}

	static String url(HttpTransportProperties http) {
		return http.baseUrl() + PATH + "/mcp";
	}

	@GetMapping({ PATH, PATH + "/mcp" })
	public Map<String, Object> metadata() {
		return Map.of("resource", http.endpointUrl(), "authorization_servers", List.of(http.baseUrl()),
				"scopes_supported", scopes.all(), "bearer_methods_supported", List.of("header"));
	}
}
