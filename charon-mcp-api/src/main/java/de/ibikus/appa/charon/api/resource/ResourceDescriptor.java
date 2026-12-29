package de.ibikus.appa.charon.api.resource;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * An entry of {@code resources/list}.
 *
 * @param size        size in bytes, {@code null} if unknown
 * @param annotations {@code null} if there are none
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceDescriptor(String uri, String name, String title, String description, String mimeType,
		Long size, ResourceAnnotations annotations) {

	public ResourceDescriptor {
		Objects.requireNonNull(uri, "uri");
		Objects.requireNonNull(name, "name");
	}

	public ResourceDescriptor(String uri, String name, String title, String description, String mimeType, Long size) {
		this(uri, name, title, description, mimeType, size, null);
	}
}
