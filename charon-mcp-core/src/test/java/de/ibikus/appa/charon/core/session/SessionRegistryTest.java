package de.ibikus.appa.charon.core.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.Principal;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

class SessionRegistryTest {

	private static final ObjectNode NO_CAPABILITIES = JsonNodeFactory.instance.objectNode();

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Instant now = Instant.parse("2026-01-01T00:00:00Z");
	private final SessionRegistry registry = new SessionRegistry(Duration.ofMinutes(30), 2, () -> now);

	private static ObjectNode message(String text) {
		return MAPPER.createObjectNode().put("method", text);
	}

	@Test
	void useKeepsASessionAliveAndSilenceEndsIt() {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		now = now.plus(Duration.ofMinutes(20));
		assertThat(registry.find(session.id(), null)).contains(session);
		now = now.plus(Duration.ofMinutes(20));
		assertThat(registry.find(session.id(), null)).contains(session);
		now = now.plus(Duration.ofMinutes(31));
		assertThat(registry.find(session.id(), null)).isEmpty();
	}

	@Test
	void sessionWithARunningRequestDoesNotExpire() {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		session.begin(MAPPER.getNodeFactory().numberNode(1));
		now = now.plus(Duration.ofHours(2));

		assertThat(registry.find(session.id(), null)).contains(session);
	}

	@Test
	void sessionBelongsToItsCaller() {
		Principal alice = () -> "alice";
		McpSession session = registry.create("v", alice, NO_CAPABILITIES);

		assertThat(registry.find(session.id(), alice)).contains(session);
		assertThat(registry.find(session.id(), () -> "bob")).isEmpty();
		assertThat(registry.find(session.id(), null)).isEmpty();
	}

	@Test
	void leastRecentlyUsedSessionMakesRoom() {
		McpSession first = registry.create("v", null, NO_CAPABILITIES);
		McpSession second = registry.create("v", null, NO_CAPABILITIES);
		registry.find(first.id(), null);
		registry.create("v", null, NO_CAPABILITIES);

		assertThat(registry.find(first.id(), null)).isPresent();
		assertThat(registry.find(second.id(), null)).isEmpty();
	}

	@Test
	void removalCancelsRunningRequests() {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		CancellationSource request = session.begin(MAPPER.getNodeFactory().numberNode(1)).orElseThrow();
		registry.remove(session);

		assertThat(request.isCancelled()).isTrue();
		assertThat(registry.find(session.id(), null)).isEmpty();
	}

	@Test
	void broadcastWaitsForTheStreamAndIsNotRepeated() throws Exception {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		registry.broadcast(message("too early"));
		session.markInitialized();
		registry.broadcast(message("changed"));
		registry.broadcast(message("changed"));

		int stream = session.openStream();
		assertThat(session.next(stream, Duration.ofSeconds(1))).contains(message("changed"));
		assertThat(session.next(stream, Duration.ofMillis(10))).isEmpty();
	}

	@Test
	void newStreamReplacesTheOldOne() throws Exception {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		session.markInitialized();
		int old = session.openStream();
		int current = session.openStream();
		registry.broadcast(message("changed"));

		assertThat(session.isOpen(old)).isFalse();
		assertThat(session.next(old, Duration.ofSeconds(5))).isEmpty();
		assertThat(session.next(current, Duration.ofSeconds(5))).isPresent();
		registry.closeAll();
		assertThat(session.isOpen(current)).isFalse();
	}

	@Test
	void sameRequestIdCannotRunTwice() {
		McpSession session = registry.create("v", null, NO_CAPABILITIES);
		var id = MAPPER.getNodeFactory().stringNode("1");
		assertThat(session.begin(id)).isPresent();
		assertThat(session.begin(id)).isEmpty();
		assertThat(session.begin(MAPPER.getNodeFactory().numberNode(1))).as("1 is not \"1\"").isPresent();
		session.end(id);
		assertThat(session.begin(id)).isPresent();
	}

	@Test
	void cancellationActionsRunOnceAlsoWhenRegisteredLate() {
		CancellationSource source = new CancellationSource();
		StringBuilder calls = new StringBuilder();
		source.onCancel(() -> {
			throw new IllegalStateException("broken action");
		});
		source.onCancel(() -> calls.append("a"));
		source.cancel();
		source.cancel();
		source.onCancel(() -> calls.append("b"));

		assertThat(calls).hasToString("ab");
	}
}
