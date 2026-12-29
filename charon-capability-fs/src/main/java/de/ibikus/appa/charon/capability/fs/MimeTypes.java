package de.ibikus.appa.charon.capability.fs;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** File types by extension, the same on every operating system, and the distinction between text and binary data. */
final class MimeTypes {

	private static final String BINARY = "application/octet-stream";
	private static final Map<String, String> BY_EXTENSION = Map.ofEntries(Map.entry("txt", "text/plain"),
			Map.entry("log", "text/plain"), Map.entry("md", "text/markdown"), Map.entry("csv", "text/csv"),
			Map.entry("html", "text/html"), Map.entry("css", "text/css"), Map.entry("js", "text/javascript"),
			Map.entry("json", "application/json"), Map.entry("xml", "application/xml"),
			Map.entry("yaml", "application/yaml"), Map.entry("yml", "application/yaml"),
			Map.entry("pdf", "application/pdf"), Map.entry("zip", "application/zip"), Map.entry("png", "image/png"),
			Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"), Map.entry("gif", "image/gif"),
			Map.entry("webp", "image/webp"), Map.entry("svg", "image/svg+xml"));

	private MimeTypes() {
	}

	static String extension(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	static String ofName(String name) {
		return BY_EXTENSION.getOrDefault(extension(name), BINARY);
	}

	/** For text whose extension says nothing about its type. */
	static String ofText(String name) {
		String type = ofName(name);
		return type.equals(BINARY) ? "text/plain" : type;
	}

	/** @return the data as text; empty if it is not UTF-8 or contains NUL characters */
	static Optional<String> text(byte[] data) {
		try {
			String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
			return text.indexOf('\0') < 0 ? Optional.of(text) : Optional.empty();
		} catch (CharacterCodingException e) {
			return Optional.empty();
		}
	}
}
