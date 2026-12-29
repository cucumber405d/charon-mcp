package de.ibikus.appa.charon.api.content;

import java.util.Base64;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The contents of one resource: text or binary data. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public sealed interface ResourceContents {

	String uri();

	String mimeType();

	static ResourceContents text(String uri, String mimeType, String text) {
		return new Text(uri, mimeType, text);
	}

	static ResourceContents blob(String uri, String mimeType, byte[] data) {
		return new Blob(uri, mimeType, Base64.getEncoder().encodeToString(data));
	}

	record Text(String uri, String mimeType, String text) implements ResourceContents {
	}

	/** @param blob the data, Base64-encoded */
	record Blob(String uri, String mimeType, String blob) implements ResourceContents {
	}
}
