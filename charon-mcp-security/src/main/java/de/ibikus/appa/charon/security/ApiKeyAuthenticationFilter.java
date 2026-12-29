package de.ibikus.appa.charon.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates a request with a valid API key. Requests without one pass unauthenticated, the security chain
 * rejects them. Not a bean: Spring Boot would register it for all paths.
 */
final class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthenticationFilter.class);

	private final McpAuthProperties properties;
	private final List<byte[]> keys;
	private final List<GrantedAuthority> authorities;

	ApiKeyAuthenticationFilter(McpAuthProperties properties) {
		this.properties = properties;
		this.keys = properties.resolvedKeys().stream().map(key -> key.getBytes(StandardCharsets.UTF_8)).toList();
		this.authorities = properties.apiKeyScopes().stream()
				.<GrantedAuthority>map(scope -> new SimpleGrantedAuthority(SecurityCallerResolver.PREFIX + scope)).toList();
		if (keys.isEmpty()) {
			log.warn("mcp.auth.mode is api-key, but no key is configured: every request will be rejected");
		}
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String key = key(request);
		if (key != null && isValid(key)) {
			Authentication caller = UsernamePasswordAuthenticationToken.authenticated("api-key", null, authorities);
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(caller);
			SecurityContextHolder.setContext(context);
		} else if (key != null) {
			log.warn("Rejected a request with an invalid API key");
		}
		chain.doFilter(request, response);
	}

	private String key(HttpServletRequest request) {
		String value = request.getHeader(properties.header());
		if (value == null || !properties.header().equalsIgnoreCase("Authorization")) {
			return value;
		}
		return value.startsWith(properties.bearerPrefix()) ? value.substring(properties.bearerPrefix().length()).trim()
				: null;
	}

	/** Compares with every key in constant time. */
	private boolean isValid(String candidate) {
		byte[] bytes = candidate.getBytes(StandardCharsets.UTF_8);
		boolean valid = false;
		for (byte[] key : keys) {
			valid |= MessageDigest.isEqual(bytes, key);
		}
		return valid;
	}
}
