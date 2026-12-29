package de.ibikus.appa.charon.api.content;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** A content block of a tool result or a prompt message, in the wire format of MCP. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = Content.Text.class, name = "text"),
		@JsonSubTypes.Type(value = Content.Image.class, name = "image"),
		@JsonSubTypes.Type(value = Content.Audio.class, name = "audio"),
		@JsonSubTypes.Type(value = Content.Link.class, name = "resource_link"),
		@JsonSubTypes.Type(value = Content.Embedded.class, name = "resource") })
@JsonInclude(JsonInclude.Include.NON_NULL)
public sealed interface Content {

	static Content text(String text) {
		return new Text(text);
	}

	record Text(String text) implements Content {
	}

	/** @param data the image, Base64-encoded */
	record Image(String data, String mimeType) implements Content {
	}

	/** @param data the audio, Base64-encoded */
	record Audio(String data, String mimeType) implements Content {
	}

	/** A reference to a resource the client can read with {@code resources/read}. */
	record Link(String uri, String name, String description, String mimeType) implements Content {
	}

	/** The contents of a resource, embedded into the message. */
	record Embedded(ResourceContents resource) implements Content {
	}
}
