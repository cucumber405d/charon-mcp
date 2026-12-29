package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

/** The login of a client that is known only by the URL of its metadata document. */
@SpringBootTest(properties = { "mcp.auth.mode=oauth", "mcp.http.public-url=https://mcp.example.org",
		"mcp.auth.oauth.trusted-client-hosts=app.example.com", "mcp.security.users[0].username=dante",
		"mcp.security.users[0].password=secret" })
@AutoConfigureMockMvc
class DocumentClientLoginTest {

	private static final String CLIENT = "https://app.example.com/client.json";
	private static final String REDIRECT = "http://localhost:53211/callback";
	private static final String VERIFIER = "verifier-with-at-least-forty-three-characters-in-it";

	@TempDir
	private static Path directory;

	@Autowired
	private MockMvc mvc;
	private MockHttpSession session;

	@TestConfiguration
	static class Documents {

		@Bean
		DocumentClients.Source documents() {
			return url -> new DocumentFetcher.Fetched("""
					{"client_id": "%s", "client_name": "<b>Example</b>", "redirect_uris": ["http://localhost/callback"]}
					""".formatted(CLIENT).getBytes(StandardCharsets.UTF_8), null);
		}
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("mcp.auth.oauth.key-file", () -> directory.resolve("jwt.json").toString());
		registry.add("charon.capabilities.fs.roots.sandbox.path", directory::toString);
		registry.add("mcp.prompts.dir", directory::toString);
	}

	@BeforeEach
	void login() throws Exception {
		String page = mvc.perform(get("/login").session(session = new MockHttpSession())).andReturn().getResponse()
				.getContentAsString();
		session = (MockHttpSession) mvc.perform(post("/login").session(session).param("username", "dante")
				.param("password", "secret").param("_csrf", first("name=\"_csrf\"[^>]*value=\"([^\"]+)\"", page)))
				.andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession();
	}

	private static String first(String regex, String text) {
		Matcher matcher = Pattern.compile(regex).matcher(text);
		assertThat(matcher.find()).as("%s in %s", regex, text).isTrue();
		return matcher.group(1);
	}

	private MockHttpServletResponse authorize(String client, String redirect, String scope) throws Exception {
		String challenge = Base64.getUrlEncoder().withoutPadding()
				.encodeToString(MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
		return mvc.perform(get("/oauth2/authorize").session(session).queryParam("response_type", "code")
				.queryParam("client_id", client).queryParam("redirect_uri", redirect).queryParam("scope", scope)
				.queryParam("state", "s t").queryParam("code_challenge", challenge).queryParam("code_challenge_method", "S256"))
				.andReturn().getResponse();
	}

	private String consentPage(MockHttpServletResponse response) throws Exception {
		assertThat(response.getRedirectedUrl()).contains("/oauth2/consent");
		String state = UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build().getQueryParams()
				.getFirst("state");
		return mvc.perform(get("/oauth2/consent").session(session).param("state",
				URLDecoder.decode(state, StandardCharsets.UTF_8))).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
	}

	private String answer(String page, String... scopes) throws Exception {
		var request = post("/oauth2/authorize").session(session).param("client_id", CLIENT).param("state",
				first("name=\"state\" value=\"([^\"]+)\"", page));
		return mvc.perform(scopes.length == 0 ? request : request.param("scope", scopes)).andReturn().getResponse()
				.getRedirectedUrl();
	}

	@Test
	void theMetadataAnnouncesBoth() throws Exception {
		for (String path : new String[] { "/.well-known/oauth-authorization-server", "/.well-known/openid-configuration" }) {
			mvc.perform(get(path)).andExpect(status().isOk())
					.andExpect(jsonPath("$.authorization_response_iss_parameter_supported").value(true))
					.andExpect(jsonPath("$.client_id_metadata_document_supported").value(true))
					.andExpect(jsonPath("$.code_challenge_methods_supported[0]").value("S256"));
		}
	}

	@Test
	void theUserSeesTheClientAndGetsATokenForIt() throws Exception {
		String page = consentPage(authorize(CLIENT, REDIRECT, "mcp files:read"));
		assertThat(page).contains("app.example.com", "&lt;b&gt;Example&lt;/b&gt;", "<b>localhost</b>", "Attention")
				.doesNotContain("<b>Example</b>");

		String callback = answer(page, "mcp");
		assertThat(callback).startsWith(REDIRECT + "?code=").contains("&state=s%20t")
				.endsWith("&iss=https%3A%2F%2Fmcp.example.org");
		mvc.perform(post("/oauth2/token").param("grant_type", "authorization_code").param("client_id", CLIENT)
				.param("code", first("code=([^&]+)", callback)).param("redirect_uri", REDIRECT)
				.param("code_verifier", VERIFIER)).andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("mcp"));

		// The next login asks again
		consentPage(authorize(CLIENT, REDIRECT, "mcp"));
	}

	@Test
	void anErrorNamesTheIssuerToo() throws Exception {
		assertThat(answer(consentPage(authorize(CLIENT, REDIRECT, "mcp")))).startsWith(REDIRECT + "?error=access_denied")
				.endsWith("&iss=https%3A%2F%2Fmcp.example.org");
		assertThat(authorize(CLIENT, REDIRECT, "unknown").getRedirectedUrl()).contains("error=invalid_scope", "&iss=");
	}

	@Test
	void unknownClientsAndAddressesGetNoRedirect() throws Exception {
		for (MockHttpServletResponse response : new MockHttpServletResponse[] {
				authorize("https://evil.example/client.json", REDIRECT, "mcp"),
				authorize(CLIENT, "http://localhost:53211/other", "mcp"),
				authorize(CLIENT, "http://localhost.evil.example/callback", "mcp"),
				authorize(CLIENT, "https://localhost/callback", "mcp"),
				// The registered client keeps its exact port
				authorize("mcp-inspector", "http://localhost:53211/oauth/callback", "mcp") }) {
			assertThat(response.getStatus()).isEqualTo(400);
			assertThat(response.getRedirectedUrl()).isNull();
		}
	}

	@Test
	void theConsentPageNeedsAPendingAuthorizationOfTheUser() throws Exception {
		mvc.perform(get("/oauth2/consent").session(session).param("state", "invented")).andExpect(status().isBadRequest());
		mvc.perform(get("/oauth2/consent").param("state", "invented")).andExpect(status().is3xxRedirection());
	}
}
