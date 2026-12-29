package de.ibikus.appa.charon.security;

import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Checks the tokens for {@code /mcp}. A type of its own, because it is stricter than the {@link JwtDecoder} of the
 * authorization server: the token must have been issued for this endpoint.
 */
record McpTokenDecoder(JwtDecoder decoder) {
}
