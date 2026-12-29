package de.ibikus.appa.charon.transport.http;

import java.util.List;

import de.ibikus.appa.charon.api.caller.Caller;
import jakarta.servlet.http.HttpServletRequest;

/** Tells the transport who sends a request. The security module provides it. */
@FunctionalInterface
public interface CallerResolver {

	Caller resolve(HttpServletRequest request);

	/** The {@code WWW-Authenticate} header for a caller that lacks scopes (RFC 6750, section 3). */
	default String challenge(List<String> requiredScopes) {
		return "Bearer error=\"insufficient_scope\", scope=\"" + String.join(" ", requiredScopes) + "\"";
	}
}
