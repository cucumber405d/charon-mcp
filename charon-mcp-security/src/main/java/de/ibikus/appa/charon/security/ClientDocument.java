package de.ibikus.appa.charon.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The rules for a Client ID Metadata Document: what a client says about itself at the URL that is its id. Everything in
 * it is a claim of the client, only the host of the URL is certain.
 */
final class ClientDocument {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final int MAX_URL = 500;
	private static final int MAX_NAME = 100;

	/** The document or its URL breaks a rule; trying again does not help. */
	static final class InvalidDocumentException extends Exception {

		private static final long serialVersionUID = 1L;

		InvalidDocumentException(String message) {
			super(message);
		}
	}

	private ClientDocument() {
	}

	static boolean isDocumentUrl(String clientId) {
		return clientId.startsWith("https://");
	}

	static URI url(String clientId) throws InvalidDocumentException {
		URI url;
		try {
			url = new URI(clientId);
		} catch (URISyntaxException e) {
			throw new InvalidDocumentException("client_id is not a valid URL");
		}
		String path = url.getRawPath();
		if (clientId.length() > MAX_URL || !"https".equals(url.getScheme()) || url.getHost() == null
				|| url.getRawUserInfo() != null || url.getRawFragment() != null || path == null || path.length() < 2
				|| Stream.of(path.toLowerCase().replace("%2e", ".").split("/")).anyMatch(Set.of(".", "..")::contains)) {
			throw new InvalidDocumentException("client_id is not a URL of the form https://host/path");
		}
		return url;
	}

	/** @param scopes what the user may grant to the client */
	static RegisteredClient read(String clientId, byte[] body, Set<String> scopes) throws InvalidDocumentException {
		JsonNode document;
		try {
			document = MAPPER.readTree(body);
		} catch (JacksonException e) {
			throw new InvalidDocumentException("the document is not JSON");
		}
		require(document.isObject(), "the document is not a JSON object");
		require(document.path("client_id").asString("").equals(clientId), "client_id differs from the URL");
		String name = document.path("client_name").asString("").strip();
		require(!name.isEmpty(), "client_name is missing");
		require(!document.has("client_secret"), "a public document must not contain a secret");
		require(document.path("token_endpoint_auth_method").asString("none").equals("none"),
				"only public clients are supported (token_endpoint_auth_method none)");
		require(strings(document, "response_types", "code").contains("code"), "response_types must contain code");
		List<String> grants = strings(document, "grant_types", "authorization_code");
		require(grants.contains("authorization_code"), "grant_types must contain authorization_code");
		Set<String> redirects = new LinkedHashSet<>(strings(document, "redirect_uris", null));
		redirects.removeIf(uri -> !isAllowedRedirect(uri));
		require(!redirects.isEmpty(), "redirect_uris contains no https URL and no http URL of the own computer");

		RegisteredClient.Builder client = RegisteredClient.withId(clientId).clientId(clientId)
				.clientName(name.length() > MAX_NAME ? name.substring(0, MAX_NAME) + "…" : name)
				.clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.redirectUris(uris -> uris.addAll(redirects)).scopes(all -> all.addAll(scopes))
				.clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build());
		if (grants.contains("refresh_token")) {
			client.authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN);
		}
		return client.build();
	}

	/** Other schemes, such as {@code cursor://}, are left out: any program can register for them. */
	private static boolean isAllowedRedirect(String redirect) {
		try {
			URI uri = new URI(redirect);
			return uri.getHost() != null && uri.getRawFragment() == null && uri.getRawUserInfo() == null
					&& ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()) && RedirectUris.isLocal(uri));
		} catch (URISyntaxException e) {
			return false;
		}
	}

	private static List<String> strings(JsonNode document, String name, String byDefault) throws InvalidDocumentException {
		JsonNode value = document.get(name);
		if (value == null && byDefault != null) {
			return List.of(byDefault);
		}
		require(value != null && value.isArray() && value.valueStream().allMatch(JsonNode::isString),
				name + " must be a list of strings");
		return value.valueStream().map(JsonNode::stringValue).toList();
	}

	private static void require(boolean condition, String message) throws InvalidDocumentException {
		if (!condition) {
			throw new InvalidDocumentException(message);
		}
	}
}
