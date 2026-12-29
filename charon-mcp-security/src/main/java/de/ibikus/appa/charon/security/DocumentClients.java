package de.ibikus.appa.charon.security;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

import de.ibikus.appa.charon.security.ClientDocument.InvalidDocumentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

/**
 * Clients that nobody has registered here: their id is an https URL at which they describe themselves (OAuth Client ID
 * Metadata Document). Only hosts the operator trusts are asked; all other ids go to the registered clients.
 */
final class DocumentClients implements RegisteredClientRepository {

	private static final Logger log = LoggerFactory.getLogger(DocumentClients.class);
	private static final int LIMIT = 100;
	private static final Duration SHORTEST = Duration.ofMinutes(1);
	private static final Duration USUAL = Duration.ofHours(1);
	private static final Duration LONGEST = Duration.ofDays(1);

	/** How a document gets here. */
	@FunctionalInterface
	interface Source {
		DocumentFetcher.Fetched fetch(URI url) throws IOException, InvalidDocumentException;
	}

	private record Known(RegisteredClient client, Instant end) {
	}

	private final RegisteredClientRepository registered;
	private final Set<String> trustedHosts;
	private final Set<String> scopes;
	private final Source source;
	private final InstantSource clock;
	private final Semaphore fetches = new Semaphore(4);
	/** Least recently used first. */
	private final Map<String, Known> cache = new LinkedHashMap<>(16, 0.75f, true) {

		private static final long serialVersionUID = 1L;

		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Known> eldest) {
			return size() > LIMIT;
		}
	};

	/** @param trustedHosts {@code *} stands for all, empty for none */
	DocumentClients(RegisteredClientRepository registered, Set<String> trustedHosts, Set<String> scopes, Source source,
			InstantSource clock) {
		this.registered = registered;
		this.trustedHosts = trustedHosts.stream().map(host -> host.strip().toLowerCase(Locale.ROOT))
				.collect(Collectors.toUnmodifiableSet());
		this.scopes = Set.copyOf(scopes);
		this.source = source;
		this.clock = clock;
	}

	@Override
	public void save(RegisteredClient client) {
		registered.save(client);
	}

	/** Both ids of a client with a document are its URL. */
	@Override
	public RegisteredClient findById(String id) {
		return ClientDocument.isDocumentUrl(id) ? findByClientId(id) : registered.findById(id);
	}

	/** @return {@code null} if the client is unknown or its document cannot be used; the reason is in the log */
	@Override
	public RegisteredClient findByClientId(String clientId) {
		RegisteredClient client = registered.findByClientId(clientId);
		if (client != null || !ClientDocument.isDocumentUrl(clientId)) {
			return client;
		}
		try {
			URI url = ClientDocument.url(clientId);
			if (!trustedHosts.contains("*") && !trustedHosts.contains(url.getHost().toLowerCase(Locale.ROOT))) {
				throw new InvalidDocumentException("the host is not in mcp.auth.oauth.trusted-client-hosts");
			}
			Known known = cached(clientId);
			return known != null && clock.instant().isBefore(known.end) ? known.client : fetch(clientId, url, known);
		} catch (InvalidDocumentException e) {
			forget(clientId);
			log.warn("Refused a client with a metadata document, host {}: {}", host(clientId), e.getMessage());
			return null;
		}
	}

	/** If the document cannot be had at the moment, the last valid one stays in use. */
	private RegisteredClient fetch(String clientId, URI url, Known known) throws InvalidDocumentException {
		if (!fetches.tryAcquire()) {
			log.warn("Too many metadata documents are being fetched at the same time");
			return known == null ? null : known.client;
		}
		try {
			DocumentFetcher.Fetched fetched = source.fetch(url);
			RegisteredClient client = ClientDocument.read(clientId, fetched.body(), scopes);
			Duration age = fetched.maxAge() == null ? USUAL : fetched.maxAge();
			age = age.compareTo(SHORTEST) < 0 ? SHORTEST : age.compareTo(LONGEST) > 0 ? LONGEST : age;
			remember(clientId, new Known(client, clock.instant().plus(age)));
			return client;
		} catch (IOException e) {
			log.warn("The metadata document of a client is not available, host {}: {}", url.getHost(), e.toString());
			return known == null ? null : known.client;
		} finally {
			fetches.release();
		}
	}

	private synchronized Known cached(String clientId) {
		return cache.get(clientId);
	}

	private synchronized void remember(String clientId, Known entry) {
		cache.put(clientId, entry);
	}

	private synchronized void forget(String clientId) {
		cache.remove(clientId);
	}

	/** Only what is safe to write to the log. */
	private static String host(String clientId) {
		return clientId.replaceFirst("^https://([\\w.-]{1,100})?.*", "$1").replaceAll("[^\\w.-]", "?");
	}
}
