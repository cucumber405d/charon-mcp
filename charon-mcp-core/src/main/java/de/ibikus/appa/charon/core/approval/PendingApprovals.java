package de.ibikus.appa.charon.core.approval;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Questions of the modern era that are waiting for an answer. The state the client carries is only a random key to an
 * entry here, so there is nothing in it to forge, and each works once: an approval must not delete two files. After a
 * restart of the server the client has to ask again.
 */
final class PendingApprovals {

	private static final int LIMIT = 10_000;
	private static final JsonMapper SORTED = JsonMapper.builder().enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED).build();

	/** @param arguments digest, because the arguments can be large and private */
	private record Call(String caller, String tool, String arguments) {
	}

	private record Entry(Call call, Instant end) {
	}

	private final Duration timeout;
	private final InstantSource clock;
	/** Oldest first; all live equally long. */
	private final Map<String, Entry> entries = new LinkedHashMap<>();

	PendingApprovals(Duration timeout, InstantSource clock) {
		this.timeout = timeout;
		this.clock = clock;
	}

	/** @return the state for the client */
	String add(String callerOrNull, String tool, ObjectNode arguments) {
		Entry entry = new Entry(new Call(callerOrNull, tool, digest(arguments)), clock.instant().plus(timeout));
		// 122 random bits from a SecureRandom
		String state = UUID.randomUUID().toString();
		synchronized (this) {
			Iterator<Entry> oldest = entries.values().iterator();
			while (oldest.hasNext() && (isOver(oldest.next()) || entries.size() >= LIMIT)) {
				oldest.remove();
			}
			entries.put(state, entry);
		}
		return state;
	}

	/** Uses up the state. @return whether it was given out for the same call of the same caller and is still valid */
	boolean take(String state, String callerOrNull, String tool, ObjectNode arguments) {
		Entry entry;
		synchronized (this) {
			entry = entries.remove(state);
		}
		return entry != null && !isOver(entry) && entry.call.equals(new Call(callerOrNull, tool, digest(arguments)));
	}

	private boolean isOver(Entry entry) {
		return !clock.instant().isBefore(entry.end);
	}

	private static String digest(ObjectNode arguments) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(SORTED.writeValueAsString(arguments).getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
