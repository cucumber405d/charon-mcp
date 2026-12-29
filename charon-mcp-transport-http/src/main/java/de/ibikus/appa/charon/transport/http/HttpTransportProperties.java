package de.ibikus.appa.charon.transport.http;

import java.net.URI;
import java.time.Duration;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * Settings of the HTTP transport.
 *
 * @param publicUrl      address under which clients reach the server, without a path; OAuth metadata and tokens
 *                       name it
 * @param allowedOrigins values of the {@code Origin} header that are accepted; requests without it, i.e. from
 *                       clients that are not browsers, are always accepted
 * @param sessionTimeout time without use after which a session ends
 * @param maxSessions    when there are more, the least recently used session ends; also the limit for the open
 *                       {@code subscriptions/listen} requests of clients without sessions
 * @param keepAlive      interval of the comments that keep an idle stream open and detect a lost connection
 */
@ConfigurationProperties(prefix = "mcp.http")
@Validated
public record HttpTransportProperties(@DefaultValue("http://localhost:8080") URI publicUrl,
		@DefaultValue({ "http://localhost:6274", "http://127.0.0.1:6274" }) Set<String> allowedOrigins,
		@DefaultValue("30m") Duration sessionTimeout, @Min(1) @DefaultValue("1000") int maxSessions,
		@DefaultValue("15s") Duration keepAlive) {

	public HttpTransportProperties {
		if (publicUrl.getHost() == null || !publicUrl.getRawPath().matches("/?") || publicUrl.getRawQuery() != null) {
			throw new IllegalArgumentException("mcp.http.public-url must be a URL without path, e.g. https://mcp.example.org");
		}
	}

	/** {@link #publicUrl} without a trailing slash. */
	public String baseUrl() {
		return publicUrl.toString().replaceAll("/$", "");
	}

	/** Address of the MCP endpoint; it identifies this server as an OAuth resource. */
	public String endpointUrl() {
		return baseUrl() + "/mcp";
	}
}
