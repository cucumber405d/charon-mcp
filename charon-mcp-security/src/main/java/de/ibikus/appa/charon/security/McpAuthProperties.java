package de.ibikus.appa.charon.security;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * How clients of {@code /mcp} authenticate.
 *
 * @param mode         {@code none}, {@code api-key} or {@code oauth}
 * @param header       header with the API key
 * @param bearerPrefix prefix of the key if the header is {@code Authorization}
 * @param apiKey       a single API key
 * @param apiKeys      several API keys
 * @param apiKeyScopes scopes of a caller with an API key; {@code *} stands for all
 * @param oauth        settings of the authorization server
 */
@ConfigurationProperties(prefix = "mcp.auth")
public record McpAuthProperties(@DefaultValue("none") Mode mode, @DefaultValue("Authorization") String header,
		@DefaultValue("Bearer ") String bearerPrefix, String apiKey, @DefaultValue List<String> apiKeys,
		@DefaultValue("*") Set<String> apiKeyScopes, @DefaultValue OAuth oauth) {

	public enum Mode {
		NONE, API_KEY, OAUTH
	}

	/**
	 * @param keyFile      the key that signs the tokens; created if it does not exist
	 * @param clientId     the registered public client
	 * @param redirectUris where the client may receive the authorization code; the default is the MCP Inspector
	 * @param trustedClientHosts hosts whose clients may use a metadata document as client id; {@code *} stands for all, empty
	 *                           for none
	 */
	public record OAuth(@DefaultValue("./data/keys/jwt-signing.json") Path keyFile,
			@DefaultValue("mcp-inspector") String clientId, @DefaultValue({ "http://localhost:6274/oauth/callback",
					"http://localhost:6274/oauth/callback/debug" }) Set<String> redirectUris,
			@DefaultValue Set<String> trustedClientHosts) {
	}

	List<String> resolvedKeys() {
		return Stream.concat(Stream.ofNullable(apiKey), apiKeys.stream()).map(String::trim)
				.filter(key -> !key.isEmpty()).toList();
	}

	/** Without the keys. */
	@Override
	public String toString() {
		return "McpAuthProperties[mode=" + mode + "]";
	}
}
