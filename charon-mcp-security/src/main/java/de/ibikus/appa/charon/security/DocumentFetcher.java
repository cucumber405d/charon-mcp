package de.ibikus.appa.charon.security;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.ibikus.appa.charon.security.ClientDocument.InvalidDocumentException;

/**
 * Fetches a metadata document from the internet. Whoever opens the login page chooses the URL, so the server must not
 * become a tool against its own network: only public addresses, no redirects, little data, little time.
 * <p>
 * The addresses are checked before the connection, which looks them up again. The name cache of the JVM makes a
 * different answer unlikely, and a server inside the network would still need a certificate for the foreign name.
 */
final class DocumentFetcher {

	private static final int MAX_SIZE = 5 * 1024;
	private static final Duration TIMEOUT = Duration.ofSeconds(5);
	private static final Pattern MAX_AGE = Pattern.compile("(?i)\\bmax-age=(\\d{1,9})\\b");

	/** @param maxAge how long the server of the client allows to keep it, {@code null} if it does not say */
	record Fetched(byte[] body, Duration maxAge) {
	}

	private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
			.connectTimeout(TIMEOUT).build();
	private final Predicate<InetAddress> allowed;

	/** @param allowed {@link PublicAddresses#contains}, except in tests */
	DocumentFetcher(Predicate<InetAddress> allowed) {
		this.allowed = allowed;
	}

	/** @throws IOException if the document cannot be had at the moment */
	Fetched fetch(URI url) throws IOException, InvalidDocumentException {
		for (InetAddress address : InetAddress.getAllByName(url.getHost())) {
			if (!allowed.test(address)) {
				throw new InvalidDocumentException("the host has an address that is not public");
			}
		}
		HttpRequest request = HttpRequest.newBuilder(url).header("Accept", "application/json").timeout(TIMEOUT).build();
		HttpResponse<byte[]> response = await(http.sendAsync(request,
				HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), MAX_SIZE)));
		if (response.statusCode() >= 500) {
			throw new IOException("status " + response.statusCode());
		}
		if (response.statusCode() != 200) {
			throw new InvalidDocumentException("status " + response.statusCode());
		}
		String type = response.headers().firstValue("Content-Type").orElse("").toLowerCase();
		if (!type.matches("application/([\\w.-]+\\+)?json\\s*(;.*)?")) {
			throw new InvalidDocumentException("the content type is not JSON");
		}
		Matcher maxAge = MAX_AGE.matcher(String.join(",", response.headers().allValues("Cache-Control")));
		return new Fetched(response.body(), maxAge.find() ? Duration.ofSeconds(Long.parseLong(maxAge.group(1))) : null);
	}

	/** The timeout of the request ends with the headers; this one includes the body. */
	private static HttpResponse<byte[]> await(CompletableFuture<HttpResponse<byte[]>> response) throws IOException {
		try {
			return response.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			response.cancel(true);
			throw new IOException("timeout", e);
		} catch (ExecutionException e) {
			throw new IOException(e.getCause());
		} catch (InterruptedException e) {
			response.cancel(true);
			Thread.currentThread().interrupt();
			throw new IOException("interrupted", e);
		}
	}
}
