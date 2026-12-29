package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;

import com.sun.net.httpserver.HttpServer;
import de.ibikus.appa.charon.security.ClientDocument.InvalidDocumentException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentFetcherTest {

	private final DocumentFetcher fetcher = new DocumentFetcher(address -> true);
	private HttpServer server;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		answer("/ok", 200, "application/json", "{}", "Cache-Control", "public, max-age=120");
		answer("/plain", 200, "text/html", "{}");
		answer("/missing", 404, "application/json", "{}");
		answer("/down", 503, "application/json", "{}");
		answer("/moved", 302, "application/json", "{}", "Location", "/ok");
		answer("/large", 200, "application/json", "x".repeat(6000));
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private void answer(String path, int status, String type, String body, String... header) {
		server.createContext(path, exchange -> {
			assertThat(exchange.getRequestHeaders().getFirst("Accept")).isEqualTo("application/json");
			exchange.getResponseHeaders().set("Content-Type", type);
			if (header.length > 0) {
				exchange.getResponseHeaders().set(header[0], header[1]);
			}
			exchange.sendResponseHeaders(status, body.length());
			exchange.getResponseBody().write(body.getBytes());
			exchange.close();
		});
	}

	private URI url(String path) {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
	}

	@Test
	void aDocumentComesWithItsLifetime() throws Exception {
		DocumentFetcher.Fetched fetched = fetcher.fetch(url("/ok"));
		assertThat(fetched.body()).asString().isEqualTo("{}");
		assertThat(fetched.maxAge()).isEqualTo(Duration.ofMinutes(2));
	}

	@ParameterizedTest
	@ValueSource(strings = { "/plain", "/missing", "/moved" })
	void otherAnswersAreInvalid(String path) {
		assertThatThrownBy(() -> fetcher.fetch(url(path))).isInstanceOf(InvalidDocumentException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/down", "/large" })
	void failures(String path) {
		assertThatThrownBy(() -> fetcher.fetch(url(path))).isInstanceOf(IOException.class);
	}

	@Test
	void theOwnNetworkIsNotReached() {
		assertThatThrownBy(() -> new DocumentFetcher(PublicAddresses::contains).fetch(url("/ok")))
				.isInstanceOf(InvalidDocumentException.class).hasMessageContaining("not public");
	}

	@ParameterizedTest
	@ValueSource(strings = { "127.0.0.1", "10.1.2.3", "172.31.0.1", "192.168.1.1", "169.254.169.254", "100.64.0.1", "0.0.0.0",
			"224.0.0.1", "255.255.255.255", "198.19.0.1", "::1", "::", "fe80::1", "fd00::1", "ff02::1", "::ffff:10.0.0.1",
			"64:ff9b::a00:1", "2002:a00:1::", "2001:db8::1", "2001::1", "3fff::1" })
	void specialAddresses(String address) throws Exception {
		assertThat(PublicAddresses.contains(InetAddress.getByName(address))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = { "8.8.8.8", "172.32.0.1", "100.128.0.1", "2606:4700::1111", "2a00:1450::1" })
	void publicAddresses(String address) throws Exception {
		assertThat(PublicAddresses.contains(InetAddress.getByName(address))).isTrue();
	}
}
