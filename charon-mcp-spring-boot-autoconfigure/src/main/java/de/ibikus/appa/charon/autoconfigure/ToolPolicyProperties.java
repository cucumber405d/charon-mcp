package de.ibikus.appa.charon.autoconfigure;

import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which tools are available.
 *
 * @param allowed names of the allowed tools; empty allows all
 * @param denied  names of the denied tools; wins over {@code allowed}
 */
@ConfigurationProperties(prefix = "mcp.tools")
public record ToolPolicyProperties(@DefaultValue Set<String> allowed, @DefaultValue Set<String> denied) {

	public boolean permits(String toolName) {
		return (allowed.isEmpty() || allowed.contains(toolName)) && !denied.contains(toolName);
	}
}
