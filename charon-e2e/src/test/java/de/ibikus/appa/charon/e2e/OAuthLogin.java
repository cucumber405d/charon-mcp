package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What a client and a person in a browser do together: discovery, login, consent, code exchange with PKCE. */
final class OAuthLogin {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final String CLIENT = "mcp-inspector";
	private static final String REDIRECT = "http://localhost:6274/oauth/callback";
	private static final String VERIFIER = "e2e-verifier-with-at-least-forty-three-characters";

	private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
	private final String server;

	OAuthLogin(String server) {
		this.server = server;
	}

	/** @return the response of the token endpoint */
	JsonNode login(String user, String password, List<String> requested, List<String> approved) throws Exception {
		JsonNode resource = MAPPER.readTree(get(server + "/.well-known/oauth-protected-resource/mcp").body());
		String issuer = resource.at("/authorization_servers/0").asString();
		JsonNode metadata = MAPPER.readTree(get(issuer + "/.well-known/oauth-authorization-server").body());
		String authorize = metadata.get("authorization_endpoint").asString();

		Map<String, String> query = new LinkedHashMap<>();
		query.put("response_type", "code");
		query.put("client_id", CLIENT);
		query.put("redirect_uri", REDIRECT);
		query.put("scope", String.join(" ", requested));
		query.put("state", "client-state");
		query.put("code_challenge", Base64.getUrlEncoder().withoutPadding()
				.encodeToString(MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII))));
		query.put("code_challenge_method", "S256");
		query.put("resource", resource.get("resource").asString());

		HttpResponse<String> toLogin = get(authorize + "?" + form(query));
		assertThat(toLogin.statusCode()).isEqualTo(302);
		String loginPage = get(location(toLogin)).body();
		HttpResponse<String> loggedIn = post(server + "/login",
				form(Map.of("username", user, "password", password, "_csrf", hiddenField(loginPage, "_csrf"))));
		assertThat(location(loggedIn)).startsWith(authorize);

		String consentPage = get(location(get(location(loggedIn)))).body();
		List<String> consent = new ArrayList<>(
				List.of(form(Map.of("client_id", CLIENT, "state", hiddenField(consentPage, "state")))));
		approved.forEach(scope -> consent.add(form(Map.of("scope", scope))));
		String callback = location(post(authorize, String.join("&", consent)));
		assertThat(callback).startsWith(REDIRECT).contains("state=client-state",
				"iss=" + URLEncoder.encode(issuer, StandardCharsets.UTF_8));
		Matcher code = Pattern.compile("[?&]code=([^&]+)").matcher(callback);
		assertThat(code.find()).as(callback).isTrue();

		return MAPPER.readTree(post(metadata.get("token_endpoint").asString(),
				"code=" + code.group(1) + "&" + form(Map.of("grant_type", "authorization_code", "client_id", CLIENT,
						"redirect_uri", REDIRECT, "code_verifier", VERIFIER))).body());
	}

	private HttpResponse<String> get(String uri) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(uri)).header("Accept", "text/html,*/*;q=0.8").build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String uri, String form) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(uri))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
	}

	private static String location(HttpResponse<String> response) {
		return response.headers().firstValue("Location")
				.map(location -> response.uri().resolve(location).toString())
				.orElseThrow(() -> new AssertionError(response.statusCode() + " without redirect: " + response.body()));
	}

	private static String hiddenField(String page, String name) {
		Matcher input = Pattern.compile("<input[^>]*name=\"" + name + "\"[^>]*>").matcher(page);
		assertThat(input.find()).as("%s in %s", name, page).isTrue();
		Matcher value = Pattern.compile("value=\"([^\"]*)\"").matcher(input.group());
		assertThat(value.find()).isTrue();
		return value.group(1);
	}

	private static String form(Map<String, String> fields) {
		return fields.entrySet().stream()
				.map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
				.collect(Collectors.joining("&"));
	}
}
