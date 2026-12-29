package de.ibikus.appa.charon.core.session;

import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.node.ObjectNode;

/**
 * The sessions of this server, in memory. A session ends when the client deletes it, after a time without use,
 * or when too many newer ones exist; the client then gets "not found" and initializes again.
 */
public final class SessionRegistry {

	private static final Logger log = LoggerFactory.getLogger(SessionRegistry.class);

	private static final class Entry {
		private final McpSession session;
		private Instant lastUse;

		private Entry(McpSession session, Instant lastUse) {
			this.session = session;
			this.lastUse = lastUse;
		}
	}

	private final Duration timeout;
	private final int maxSessions;
	private final InstantSource clock;
	/** Least recently used first. */
	private final Map<String, Entry> sessions = new LinkedHashMap<>(16, 0.75f, true);

	public SessionRegistry(Duration timeout, int maxSessions, InstantSource clock) {
		this.timeout = timeout;
		this.maxSessions = maxSessions;
		this.clock = clock;
	}

	/** @param clientCapabilities as declared in {@code initialize} */
	public McpSession create(String protocolVersion, Principal ownerOrNull, ObjectNode clientCapabilities) {
		McpSession session = new McpSession(UUID.randomUUID().toString(), protocolVersion, name(ownerOrNull),
				clientCapabilities);
		List<McpSession> ended = new ArrayList<>();
		synchronized (this) {
			sessions.values().removeIf(entry -> isExpired(entry) && ended.add(entry.session));
			while (sessions.size() >= maxSessions) {
				var oldest = sessions.entrySet().iterator();
				ended.add(oldest.next().getValue().session);
				oldest.remove();
			}
			sessions.put(session.id(), new Entry(session, clock.instant()));
		}
		ended.forEach(McpSession::close);
		log.debug("MCP session created, {} ended", ended.size());
		return session;
	}

	/**
	 * Finds a session and counts as use.
	 *
	 * @return empty if the session is unknown, has expired or belongs to another caller
	 */
	public Optional<McpSession> find(String id, Principal callerOrNull) {
		McpSession expired;
		synchronized (this) {
			Entry entry = sessions.get(id);
			if (entry == null || !Objects.equals(entry.session.owner(), name(callerOrNull))) {
				return Optional.empty();
			}
			if (!isExpired(entry)) {
				entry.lastUse = clock.instant();
				return Optional.of(entry.session);
			}
			sessions.remove(id);
			expired = entry.session;
		}
		expired.close();
		return Optional.empty();
	}

	public void remove(McpSession session) {
		synchronized (this) {
			sessions.remove(session.id());
		}
		session.close();
	}

	/** Sends a message that belongs to no request to every client. */
	public void broadcast(ObjectNode message) {
		all().forEach(session -> session.post(message));
	}

	/**
	 * Sends a message to the clients that have subscribed to a resource.
	 *
	 * @param message creates the message for the URI as written by the client
	 */
	public void notifySubscribers(String canonicalUri, Function<String, ObjectNode> message) {
		all().forEach(session -> session.subscription(canonicalUri).map(message).ifPresent(session::post));
	}

	/** Ends all sessions, for the shutdown of the server. */
	public void closeAll() {
		List<McpSession> all = all();
		synchronized (this) {
			sessions.clear();
		}
		all.forEach(McpSession::close);
	}

	private synchronized List<McpSession> all() {
		return sessions.values().stream().map(entry -> entry.session).toList();
	}

	private boolean isExpired(Entry entry) {
		return !entry.session.isBusy() && entry.lastUse.plus(timeout).isBefore(clock.instant());
	}

	private static String name(Principal principal) {
		return principal == null ? null : principal.getName();
	}
}
