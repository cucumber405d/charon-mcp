package de.ibikus.appa.charon.security;

import java.net.URI;
import java.security.Principal;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

/**
 * Asks the user which scopes a client gets. Unlike the page of Spring Security it shows who the client is and where the
 * answer goes, which MCP requires for clients with a metadata document. All of it comes from the pending
 * authorization, nothing from the address of the page, which anybody can write.
 */
@RestController
class ConsentPage {

	static final String PATH = "/oauth2/consent";
	private static final OAuth2TokenType STATE = new OAuth2TokenType("state");

	private final OAuth2AuthorizationService authorizations;
	private final OAuth2AuthorizationConsentService consents;
	private final RegisteredClientRepository clients;

	ConsentPage(OAuth2AuthorizationService authorizations, OAuth2AuthorizationConsentService consents,
			RegisteredClientRepository clients) {
		this.authorizations = authorizations;
		this.consents = consents;
		this.clients = clients;
	}

	@GetMapping(path = PATH, produces = MediaType.TEXT_HTML_VALUE)
	String show(@RequestParam String state, Principal user) {
		OAuth2Authorization pending = authorizations.findByToken(state, STATE);
		RegisteredClient client = pending == null || !pending.getPrincipalName().equals(user.getName()) ? null
				: clients.findById(pending.getRegisteredClientId());
		if (client == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No pending authorization");
		}
		OAuth2AuthorizationRequest request = pending.getAttribute(OAuth2AuthorizationRequest.class.getName());
		OAuth2AuthorizationConsent consent = consents.findById(client.getId(), user.getName());
		Set<String> granted = consent == null ? Set.of() : consent.getScopes();
		Set<String> open = new TreeSet<>(request.getScopes());
		// Spring Security grants it together with any other scope
		open.remove(OidcScopes.OPENID);
		Set<String> known = open.stream().filter(granted::contains).collect(Collectors.toCollection(TreeSet::new));
		open.removeAll(known);
		String redirect = request.getRedirectUri() == null ? client.getRedirectUris().iterator().next()
				: request.getRedirectUri();
		return page(client, URI.create(redirect), user.getName(), open, known, state);
	}

	private static String page(RegisteredClient client, URI redirect, String user, Set<String> open, Set<String> known,
			String state) {
		String who = ClientDocument.isDocumentUrl(client.getClientId())
				? "<p>A program of <b>%s</b> that calls itself “<bdi>%s</bdi>” wants to use Charon as <b>%s</b>.</p>".formatted(
						html(URI.create(client.getClientId()).getHost()), html(client.getClientName()), html(user))
				: "<p>The client <b>%s</b> wants to use Charon as <b>%s</b>.</p>".formatted(html(client.getClientId()),
						html(user));
		String warning = RedirectUris.isLocal(redirect)
				? "<p><b>Attention:</b> the answer goes to a program on your own computer, and Charon cannot check which one. "
						+ "Continue only if you have just started this login yourself.</p>"
				: "";
		String boxes = open.stream().map(ConsentPage::html).map(
				scope -> "<p><label><input type=\"checkbox\" name=\"scope\" value=\"%s\"> %s</label></p>".formatted(scope, scope))
				.collect(Collectors.joining("\n"));
		String before = known.isEmpty() ? "" : "<p>Already allowed: " + html(String.join(", ", known)) + "</p>";
		String hidden = "<input type=\"hidden\" name=\"client_id\" value=\"%s\"><input type=\"hidden\" name=\"state\" value=\"%s\">"
				.formatted(html(client.getClientId()), html(state));
		return """
				<!DOCTYPE html>
				<html lang="en">
				<head>
				<meta charset="utf-8">
				<meta name="viewport" content="width=device-width, initial-scale=1">
				<title>Allow access?</title>
				<link href="/default-ui.css" rel="stylesheet">
				</head>
				<body>
				<div class="content">
				<h2>Allow access?</h2>
				%s
				<p>The answer goes to <b>%s</b>.</p>
				%s
				<form method="post" action="/oauth2/authorize">
				%s
				<p>What may it do?</p>
				%s
				%s
				<button type="submit" class="primary">Allow the selected</button>
				</form>
				<form method="post" action="/oauth2/authorize">
				%s
				<button type="submit">Refuse</button>
				</form>
				</div>
				</body>
				</html>
				""".formatted(who, html(redirect.getHost()), warning, hidden, boxes, before, hidden);
	}

	private static String html(String text) {
		return HtmlUtils.htmlEscape(String.valueOf(text));
	}
}
