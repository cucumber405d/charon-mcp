package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import de.ibikus.appa.charon.testsupport.McpSessions;

/** Which tokens open {@code /mcp}, and what they allow. The login itself is covered by the module charon-e2e. */
@SpringBootTest(properties = { "mcp.auth.mode=oauth", "mcp.http.public-url=https://mcp.example.org/" })
@AutoConfigureMockMvc
class McpOAuthModeTest {

	private static final String ISSUER = "https://mcp.example.org";
	private static final String AUDIENCE = ISSUER + "/mcp";
	private static final Path DIRECTORY = directory();
	private static final Path KEY = DIRECTORY.resolve("keys/jwt.json");

	@Autowired
	private MockMvc mvc;

	private static Path directory() {
		try {
			Path directory = Files.createTempDirectory("mcp-oauth-test-");
			Files.writeString(directory.resolve("secret-name.txt"), "secret content");
			Files.createDirectory(directory.resolve("prompts"));
			Files.writeString(directory.resolve("prompts/show.yaml"), """
					name: show
					inputSchema:
					  type: object
					  properties: {path: {type: string}}
					messagesTemplate:
					  - role: user
					    content: "file: {{fileContent}}"
					""");
			return directory;
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("mcp.prompts.dir", () -> DIRECTORY.resolve("prompts").toString());
		registry.add("charon.capabilities.fs.roots.sandbox.path", DIRECTORY::toString);
		registry.add("mcp.auth.oauth.key-file", KEY::toString);
	}

	/** Signed with the key from the file, as another instance of the server or the one before a restart would do. */
	private static String token(String issuer, String audience, String... scopes) throws Exception {
		RSAKey key = RSAKey.parse(Files.readString(KEY));
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
				new JWTClaimsSet.Builder().subject("dante").issuer(issuer).audience(audience)
						.claim("scope", List.of(scopes)).expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

	private ResultActions initialize(String token) throws Exception {
		return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(McpSessions.INITIALIZE)
				.header("Authorization", "Bearer " + token));
	}

	@Test
	void withoutATokenTheClientLearnsWhereToGetOne() throws Exception {
		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(McpSessions.INITIALIZE))
				.andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate",
						containsString("resource_metadata=\"" + ISSUER + "/.well-known/oauth-protected-resource/mcp\"")));

		mvc.perform(get("/.well-known/oauth-protected-resource/mcp")).andExpect(status().isOk())
				.andExpect(jsonPath("$.resource").value(AUDIENCE))
				.andExpect(jsonPath("$.authorization_servers[0]").value(ISSUER))
				.andExpect(jsonPath("$.scopes_supported", containsInAnyOrder("mcp", "files:read", "files:write")));
	}

	@Test
	void onlyTokensOfThisIssuerForThisEndpointAreAccepted() throws Exception {
		initialize(token(ISSUER, AUDIENCE, "mcp")).andExpect(status().isOk());
		// The audience of an ID token is the client
		initialize(token(ISSUER, "mcp-inspector", "openid")).andExpect(status().isUnauthorized());
		initialize(token("https://other.example.org", AUDIENCE, "mcp")).andExpect(status().isUnauthorized());
		initialize("not-a-token").andExpect(status().isUnauthorized());
	}

	@Test
	void readScopeAllowsReadingOnly() throws Exception {
		McpAuthTestCalls calls = new McpAuthTestCalls(mvc, token(ISSUER, AUDIENCE, "mcp", "files:read"));

		calls.tool("fs.read", "{\"path\":\"sandbox/secret-name.txt\"}").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.isError").value(false));
		calls.tool("fs.delete", "{\"path\":\"sandbox/secret-name.txt\"}").andExpect(status().isForbidden())
				.andExpect(header().string("WWW-Authenticate", "Bearer error=\"insufficient_scope\", scope=\"files:write\""
						+ ", resource_metadata=\"" + ISSUER + "/.well-known/oauth-protected-resource/mcp\""));
		assertThat(DIRECTORY.resolve("secret-name.txt")).exists();
	}

	@Test
	void withoutTheReadScopeNoWayLeadsToAFile() throws Exception {
		McpAuthTestCalls calls = new McpAuthTestCalls(mvc, token(ISSUER, AUDIENCE, "mcp"));
		String uri = "{\"uri\":\"charon-fs://sandbox/secret-name.txt\"}";
		String complete = "{\"ref\":{\"type\":\"ref/prompt\",\"name\":\"show\"},\"argument\":{\"name\":\"path\",\"value\":\"\"}}";
		String prompt = "{\"name\":\"show\",\"arguments\":{\"path\":\"sandbox/secret-name.txt\"}}";

		calls.tool("ping", "{}").andExpect(status().isOk());
		calls.tool("fs.read", "{\"path\":\"sandbox/secret-name.txt\"}").andExpect(status().isForbidden());
		calls.tool("fs.list", "{}").andExpect(status().isForbidden());
		calls.call("resources/read", uri).andExpect(status().isForbidden());
		for (ResultActions answer : List.of(calls.call("resources/list", "{}"), calls.call("prompts/get", prompt),
				calls.call("completion/complete", complete))) {
			answer.andExpect(status().isOk());
			assertThat(answer.andReturn().getResponse().getContentAsString()).contains("result").doesNotContain("secret");
		}
	}
}
