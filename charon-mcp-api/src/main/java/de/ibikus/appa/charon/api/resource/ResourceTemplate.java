package de.ibikus.appa.charon.api.resource;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * An entry of {@code resources/templates/list}.
 *
 * @param uriTemplate RFC 6570 template, e.g. <code>charon-fs://{+path}</code>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceTemplate(String uriTemplate, String name, String title, String description, String mimeType) {

	public ResourceTemplate {
		Objects.requireNonNull(uriTemplate, "uriTemplate");
		Objects.requireNonNull(name, "name");
	}
}
