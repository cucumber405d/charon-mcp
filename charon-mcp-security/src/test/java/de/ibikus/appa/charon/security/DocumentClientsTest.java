package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

class DocumentClientsTest {

	private static final String ID = ClientDocumentTest.ID;

	private String body = ClientDocumentTest.VALID;
	private Duration maxAge = Duration.ofMinutes(10);
	private Instant now = Instant.EPOCH;
	private int fetches;

	private DocumentClients clients(String... trusted) {
		RegisteredClient known = RegisteredClient.withId("1").clientId("inspector")
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE).redirectUri("http://localhost/cb").build();
		return new DocumentClients(new InMemoryRegisteredClientRepository(known), Set.of(trusted), Set.of("mcp"), url -> {
			fetches++;
			if (body == null) {
				throw new IOException("down");
			}
			return new DocumentFetcher.Fetched(body.getBytes(StandardCharsets.UTF_8), maxAge);
		}, () -> now);
	}

	@Test
	void onlyTrustedHostsAreAsked() {
		assertThat(clients().findByClientId(ID)).isNull();
		assertThat(clients("example.com", "other.example").findByClientId(ID)).isNull();
		assertThat(clients("*").findByClientId("unknown")).isNull();
		assertThat(clients("*").findByClientId("inspector")).isNotNull();
		assertThat(fetches).isZero();

		assertThat(clients("App.Example.com").findByClientId(ID)).isNotNull();
		assertThat(clients("*").findById(ID)).isNotNull();
	}

	@Test
	void aDocumentIsKeptAsLongAsItsServerAllows() {
		DocumentClients clients = clients("*");
		clients.findByClientId(ID);
		now = now.plus(Duration.ofMinutes(9));
		clients.findByClientId(ID);
		assertThat(fetches).isEqualTo(1);
		now = now.plus(Duration.ofMinutes(1));
		maxAge = Duration.ofDays(1000);
		clients.findByClientId(ID);
		assertThat(fetches).isEqualTo(2);
		now = now.plus(Duration.ofDays(1));
		clients.findByClientId(ID);
		assertThat(fetches).isEqualTo(3);
	}

	@Test
	void anOutageKeepsTheClientAndAnInvalidDocumentEndsIt() {
		DocumentClients clients = clients("*");
		clients.findByClientId(ID);
		now = now.plus(Duration.ofHours(1));
		body = null;
		assertThat(clients.findByClientId(ID)).isNotNull();
		body = "{}";
		assertThat(clients.findByClientId(ID)).isNull();
		body = null;
		assertThat(clients.findByClientId(ID)).isNull();
		body = ClientDocumentTest.VALID;
		assertThat(clients.findByClientId(ID)).isNotNull();
	}
}
