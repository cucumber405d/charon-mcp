package de.ibikus.appa.charon.autoconfigure;

import java.time.Duration;
import java.util.Set;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which tools are available, and which of them run only after a person has agreed.
 *
 * @param allowed  names of the allowed tools; empty allows all
 * @param denied   names of the denied tools; wins over {@code allowed}
 * @param approval when the client has to ask its user
 */
@ConfigurationProperties(prefix = "mcp.tools")
public record ToolPolicyProperties(@DefaultValue Set<String> allowed, @DefaultValue Set<String> denied,
		@DefaultValue Approval approval) {

	/**
	 * Tools that always need approval by their own declaration are not affected.
	 *
	 * @param risks   risk levels whose tools need approval; empty for none
	 * @param tools   names of further tools that need approval
	 * @param timeout how long an answer may take
	 */
	public record Approval(@DefaultValue("DESTRUCTIVE") Set<RiskLevel> risks, @DefaultValue Set<String> tools,
			@DefaultValue("5m") Duration timeout) {

		boolean requiredFor(ToolDescriptor tool) {
			return tool.alwaysApproved() || risks.contains(tool.risk()) || tools.contains(tool.name());
		}
	}

	public boolean permits(String toolName) {
		return (allowed.isEmpty() || allowed.contains(toolName)) && !denied.contains(toolName);
	}
}
