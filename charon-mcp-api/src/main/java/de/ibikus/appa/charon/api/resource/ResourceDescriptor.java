package de.ibikus.appa.charon.api.resource;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * An entry of {@code resources/list}.
 *
 * @param size size in bytes, {@code null} if unknown
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceDescriptor(String uri, String name, String title, String description, String mimeType,
		Long size) {

	public ResourceDescriptor {
		Objects.requireNonNull(uri, "uri");
		Objects.requireNonNull(name, "name");
	}
}
