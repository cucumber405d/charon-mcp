package de.ibikus.appa.charon.api.tool;

import java.util.Objects;

/**
 * How a tool presents itself to the client.
 *
 * @param name        unique name, e.g. {@code fs.read_file}
 * @param title       display name for people
 * @param description what the tool does, written for the model
 * @param risk        what the tool can do to the outside world
 * @param annotations hints for the client, by default derived from the risk
 */
public record ToolDescriptor(String name, String title, String description, RiskLevel risk,
		ToolAnnotations annotations) {

	public ToolDescriptor {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(description, "description");
		Objects.requireNonNull(risk, "risk");
		Objects.requireNonNull(annotations, "annotations");
	}

	public ToolDescriptor(String name, String title, String description, RiskLevel risk) {
		this(name, title, description, risk, ToolAnnotations.of(risk));
	}
}
