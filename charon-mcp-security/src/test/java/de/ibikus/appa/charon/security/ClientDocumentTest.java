package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import de.ibikus.appa.charon.security.ClientDocument.InvalidDocumentException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

class ClientDocumentTest {

	static final String ID = "https://app.example.com/client.json";
	static final String VALID = """
			{"client_id": "https://app.example.com/client.json", "client_name": "Example",
			 "redirect_uris": ["http://localhost/callback", "https://app.example.com/cb", "cursor://x/cb", "http://evil.example/cb"],
			 "grant_types": ["authorization_code", "refresh_token", "client_credentials"], "token_endpoint_auth_method": "none"}""";

	private static RegisteredClient read(String json) throws InvalidDocumentException {
		return ClientDocument.read(ID, json.getBytes(StandardCharsets.UTF_8), Set.of("mcp"));
	}

	@Test
	void aDocumentBecomesAPublicClientWithPkceAndConsent() throws Exception {
		RegisteredClient client = read(VALID);

		assertThat(client.getClientId()).isEqualTo(ID);
		assertThat(client.getClientName()).isEqualTo("Example");
		assertThat(client.getRedirectUris()).containsExactlyInAnyOrder("http://localhost/callback",
				"https://app.example.com/cb");
		assertThat(client.getAuthorizationGrantTypes()).containsExactlyInAnyOrder(
				AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN);
		assertThat(client.getClientSettings().isRequireProofKey()).isTrue();
		assertThat(client.getClientSettings().isRequireAuthorizationConsent()).isTrue();
		assertThat(client.getScopes()).containsExactly("mcp");
	}

	@ParameterizedTest
	@ValueSource(strings = { "no json", "[]", "{\"client_id\":\"https://app.example.com/client.json\"}",
			"{\"client_id\":\"https://app.example.com/other.json\",\"client_name\":\"x\",\"redirect_uris\":[\"https://a.example/\"]}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\"}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\",\"redirect_uris\":[\"javascript:alert(1)\"]}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\",\"redirect_uris\":[\"https://a.example/\"],\"client_secret\":\"s\"}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\",\"redirect_uris\":[\"https://a.example/\"],\"token_endpoint_auth_method\":\"private_key_jwt\"}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\",\"redirect_uris\":[\"https://a.example/\"],\"grant_types\":[\"implicit\"]}",
			"{\"client_id\":\"https://app.example.com/client.json\",\"client_name\":\"x\",\"redirect_uris\":[\"https://a.example/\"],\"response_types\":[\"token\"]}" })
	void otherDocumentsAreRefused(String json) {
		assertThatThrownBy(() -> read(json)).isInstanceOf(InvalidDocumentException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "http://a.example/c", "https://a.example", "https://a.example/", "https://user@a.example/c",
			"https://a.example/c#x", "https://a.example/x/../c", "https://a.example/%2E%2e/c", "https:///c", "https://a b/c" })
	void otherUrlsAreRefused(String url) {
		assertThatThrownBy(() -> ClientDocument.url(url)).isInstanceOf(InvalidDocumentException.class);
	}
}
