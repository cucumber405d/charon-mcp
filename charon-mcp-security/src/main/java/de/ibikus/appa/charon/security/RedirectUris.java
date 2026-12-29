package de.ibikus.appa.charon.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;
import java.util.function.Consumer;

import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

/**
 * Checks the redirect URI of an authorization request. Spring Security compares it exactly and leaves only the port of a
 * loopback address open (RFC 8252). Command line clients register {@code http://localhost/callback} instead and take any
 * free port; for clients with a metadata document this is accepted too.
 */
final class RedirectUris implements Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> {

	@Override
	public void accept(OAuth2AuthorizationCodeRequestAuthenticationContext context) {
		OAuth2AuthorizationCodeRequestAuthenticationToken request = context.getAuthentication();
		if (!isLocalhostWithAnotherPort(request.getRedirectUri(), context.getRegisteredClient())) {
			OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_REDIRECT_URI_VALIDATOR.accept(context);
		}
		OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_SCOPE_VALIDATOR.accept(context);
	}

	private static boolean isLocalhostWithAnotherPort(String requested, RegisteredClient client) {
		return requested != null && ClientDocument.isDocumentUrl(client.getClientId())
				&& client.getRedirectUris().stream().anyMatch(registered -> differsOnlyInPort(requested, registered));
	}

	private static boolean differsOnlyInPort(String requested, String registered) {
		try {
			URI a = new URI(requested);
			URI b = new URI(registered);
			return "http".equals(a.getScheme()) && "http".equals(b.getScheme()) && "localhost".equals(a.getHost())
					&& "localhost".equals(b.getHost()) && a.getRawUserInfo() == null && a.getRawFragment() == null
					&& Objects.equals(a.getRawPath(), b.getRawPath()) && Objects.equals(a.getRawQuery(), b.getRawQuery());
		} catch (URISyntaxException e) {
			return false;
		}
	}

	/** Whether the URI leads to a program on the computer of the user. */
	static boolean isLocal(URI uri) {
		String host = String.valueOf(uri.getHost());
		return host.equals("localhost") || host.equals("[::1]") || host.matches("127(\\.\\d{1,3}){3}");
	}
}
