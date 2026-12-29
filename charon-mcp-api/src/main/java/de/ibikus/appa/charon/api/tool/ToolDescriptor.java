package de.ibikus.appa.charon.api.tool;

import java.util.Objects;
import java.util.Set;

/**
 * How a tool presents itself to the client.
 *
 * @param name        unique name, e.g. {@code fs.read}
 * @param title       display name for people
 * @param description what the tool does, written for the model
 * @param risk        what the tool can do to the outside world
 * @param annotations hints for the client, by default derived from the risk
 * @param requiredScopes scopes the caller needs, all of them; by default none
 * @param alwaysApproved a person has to agree to every call, whatever the configuration says; by default the risk decides
 */
public record ToolDescriptor(String name, String title, String description, RiskLevel risk,
		ToolAnnotations annotations, Set<String> requiredScopes, boolean alwaysApproved) {

	public ToolDescriptor {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(description, "description");
		Objects.requireNonNull(risk, "risk");
		Objects.requireNonNull(annotations, "annotations");
		requiredScopes = Set.copyOf(requiredScopes);
	}

	public ToolDescriptor(String name, String title, String description, RiskLevel risk, ToolAnnotations annotations) {
		this(name, title, description, risk, annotations, Set.of(), false);
	}

	public ToolDescriptor(String name, String title, String description, RiskLevel risk) {
		this(name, title, description, risk, ToolAnnotations.of(risk));
	}

	/** The same tool, only for callers with these scopes, e.g. {@code files:read}. */
	public ToolDescriptor requiring(String... scopes) {
		return new ToolDescriptor(name, title, description, risk, annotations, Set.of(scopes), alwaysApproved);
	}

	/** The same tool, but no configuration can switch off the question to the person at the client. */
	public ToolDescriptor withApproval() {
		return new ToolDescriptor(name, title, description, risk, annotations, requiredScopes, true);
	}
}
