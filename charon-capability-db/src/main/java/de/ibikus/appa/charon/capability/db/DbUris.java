package de.ibikus.appa.charon.capability.db;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.error.McpException;

/** Resource URIs {@code db://<schema>} and {@code db://<schema>/<table>}, percent-encoded. */
final class DbUris {

	static final String PREFIX = "db://";
	static final String SCHEMA_TEMPLATE = PREFIX + "{schema}";
	static final String TABLE_TEMPLATE = PREFIX + "{schema}/{table}";

	private DbUris() {
	}

	/** @param names a schema, or a schema and a table */
	static String toUri(String... names) {
		return PREFIX + String.join("/", Stream.of(names)
				.map(name -> URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20")).toList());
	}

	/** @return a schema, or a schema and a table */
	static List<String> toNames(String uri) {
		String path = uri.substring(PREFIX.length());
		List<String> names;
		try {
			names = Stream.of(path.split("/", -1))
					.map(name -> URLDecoder.decode(name.replace("+", "%2B"), StandardCharsets.UTF_8)).toList();
		} catch (IllegalArgumentException e) {
			throw McpException.invalidParams("Malformed URI: " + uri);
		}
		if (names.size() > 2 || names.stream().anyMatch(String::isBlank)) {
			throw McpException.resourceNotFound(uri);
		}
		return names;
	}
}
