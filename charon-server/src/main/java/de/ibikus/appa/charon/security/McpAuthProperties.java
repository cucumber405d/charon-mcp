package de.ibikus.appa.charon.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "mcp.auth")
public class McpAuthProperties {

	public enum Mode {
		none, api_key, oauth
	}

	/**
	 * Authentication mode.
	 *
	 * In application.yml use one of: none | api-key | oauth
	 *
	 * Spring Boot's relaxed binding maps the YAML value "api-key"
	 * to the enum constant "api_key".
	 */
	private Mode mode = Mode.none;

	private String header = "Authorization";
	private String bearerPrefix = "Bearer ";

	private String apiKey;
	private String apiKeys;

	// getters/setters

	public Mode getMode() {
		return mode;
	}

	public void setMode(Mode mode) {
		this.mode = mode;
	}

	public String getHeader() {
		return header;
	}

	public void setHeader(String header) {
		this.header = header;
	}

	public String getBearerPrefix() {
		return bearerPrefix;
	}

	public void setBearerPrefix(String bearerPrefix) {
		this.bearerPrefix = bearerPrefix;
	}

	public String getApiKey() {
		return apiKey;
	}

	public void setApiKey(String apiKey) {
		this.apiKey = apiKey;
	}

	public String getApiKeys() {
		return apiKeys;
	}

	public void setApiKeys(String apiKeys) {
		this.apiKeys = apiKeys;
	}

	public List<String> resolvedKeys() {
		List<String> keys = new ArrayList<>();
		if (apiKey != null && !apiKey.isBlank())
			keys.add(apiKey.trim());
		if (apiKeys != null && !apiKeys.isBlank()) {
			for (String k : apiKeys.split(",")) {
				if (!k.isBlank())
					keys.add(k.trim());
			}
		}
		return keys;
	}
}
