package de.ibikus.appa.charon.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * Sends the user back to the client with the code or the error, and with {@code iss} (RFC 9207): a client that uses
 * several authorization servers sees from it which one has answered. Spring Security does not add it.
 */
final class AuthorizationResponses implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

	private final String issuer;

	AuthorizationResponses(String issuer) {
		this.issuer = issuer;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		var granted = (OAuth2AuthorizationCodeRequestAuthenticationToken) authentication;
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put(OAuth2ParameterNames.CODE, granted.getAuthorizationCode().getTokenValue());
		redirect(response, granted, parameters);
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		var refused = exception instanceof OAuth2AuthorizationCodeRequestAuthenticationException e
				? e.getAuthorizationCodeRequestAuthentication() : null;
		OAuth2Error error = exception instanceof OAuth2AuthenticationException e ? e.getError()
				: new OAuth2Error("server_error");
		if (refused == null || refused.getRedirectUri() == null || refused.getRedirectUri().isBlank()) {
			// The address of the client is not known for certain
			response.sendError(HttpStatus.BAD_REQUEST.value(), error.toString());
			return;
		}
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put(OAuth2ParameterNames.ERROR, error.getErrorCode());
		parameters.put(OAuth2ParameterNames.ERROR_DESCRIPTION, error.getDescription());
		parameters.put(OAuth2ParameterNames.ERROR_URI, error.getUri());
		redirect(response, refused, parameters);
	}

	private void redirect(HttpServletResponse response, OAuth2AuthorizationCodeRequestAuthenticationToken request,
			Map<String, String> parameters) throws IOException {
		parameters.put(OAuth2ParameterNames.STATE, request.getState());
		parameters.put("iss", issuer);
		UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(request.getRedirectUri());
		parameters.forEach((name, value) -> {
			if (value != null && !value.isBlank()) {
				uri.queryParam(name, UriUtils.encode(value, StandardCharsets.UTF_8));
			}
		});
		response.sendRedirect(uri.build(true).toUriString());
	}
}
