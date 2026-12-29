package de.ibikus.appa.charon.api.tool;

import java.util.Objects;
import java.util.Set;

/**
 * How a tool presents itself to the client.
 *
 * @param name        unique name, e.g. {@code fs.read_file}
 * @param title       display name for people
 * @param description what the tool does, written for the model
 * @param risk        what the tool can do to the outside world
 * @param annotations hints for the client, by default derived from the risk
 * @param requiredScopes scopes the caller needs, all of them; by default none
 */
public record ToolDescriptor(String name, String title, String description, RiskLevel risk,
		ToolAnnotations annotations, Set<String> requiredScopes) {

	public ToolDescriptor {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(description, "description");
		Objects.requireNonNull(risk, "risk");
		Objects.requireNonNull(annotations, "annotations");
		requiredScopes = Set.copyOf(requiredScopes);
	}

	public ToolDescriptor(String name, String title, String description, RiskLevel risk, ToolAnnotations annotations) {
		this(name, title, description, risk, annotations, Set.of());
	}

	public ToolDescriptor(String name, String title, String description, RiskLevel risk) {
		this(name, title, description, risk, ToolAnnotations.of(risk));
	}

	/** The same tool, only for callers with these scopes, e.g. {@code files:read}. */
	public ToolDescriptor requiring(String... scopes) {
		return new ToolDescriptor(name, title, description, risk, annotations, Set.of(scopes));
	}
}
