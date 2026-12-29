package de.ibikus.appa.charon.api.resource;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Hints for the client about a resource.
 *
 * @param lastModified time of the last change, ISO 8601
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceAnnotations(String lastModified) {

	public static ResourceAnnotations modified(Instant time) {
		return new ResourceAnnotations(time.toString());
	}
}
