package de.ibikus.appa.charon.security;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.transport.http.CallerResolver;
import de.ibikus.appa.charon.transport.http.HttpTransportProperties;
import jakarta.servlet.http.HttpServletRequest;

/** Reads the caller from the authentication of Spring Security; a scope is an authority {@code SCOPE_…}. */
final class SecurityCallerResolver implements CallerResolver {

	static final String PREFIX = "SCOPE_";
	private static final String ALL = PREFIX + "*";

	private final McpAuthProperties.Mode mode;
	private final HttpTransportProperties http;

	SecurityCallerResolver(McpAuthProperties.Mode mode, HttpTransportProperties http) {
		this.mode = mode;
		this.http = http;
	}

	@Override
	public Caller resolve(HttpServletRequest request) {
		if (mode == McpAuthProperties.Mode.NONE) {
			return Caller.UNRESTRICTED;
		}
		Principal principal = request.getUserPrincipal();
		Set<String> authorities = principal instanceof Authentication authentication
				? authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet())
				: Set.of();
		return new AuthenticatedCaller(Optional.ofNullable(principal), authorities);
	}

	@Override
	public String challenge(List<String> requiredScopes) {
		String challenge = CallerResolver.super.challenge(requiredScopes);
		return mode == McpAuthProperties.Mode.OAUTH
				? challenge + ", resource_metadata=\"" + ProtectedResourceMetadata.url(http) + "\""
				: challenge;
	}

	private record AuthenticatedCaller(Optional<Principal> principal, Set<String> authorities) implements Caller {

		@Override
		public boolean hasScope(String scope) {
			return authorities.contains(PREFIX + scope) || authorities.contains(ALL);
		}
	}
}
