package de.ibikus.appa.charon.capability.fs;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import de.ibikus.appa.charon.api.error.McpException;

/** Maps sandbox paths to resource URIs ({@code mcp://fs/<path>}, percent-encoded) and back. */
final class FsUris {

	static final String PREFIX = "mcp://fs/";

	private FsUris() {
	}

	static String toUri(String path) {
		return PREFIX + URLEncoder.encode(path, StandardCharsets.UTF_8).replace("+", "%20").replace("%2F", "/");
	}

	/**
	 * Some clients fill the template <code>mcp://fs/{path}</code> with a complete URI, which gives
	 * {@code mcp://fs/mcp%3A%2F%2Ffs%2Fa.txt}; such a nested URI is unwrapped.
	 */
	static String toPath(String uri) {
		if (!uri.startsWith(PREFIX)) {
			throw McpException.resourceNotFound(uri);
		}
		String path = decode(uri, uri.substring(PREFIX.length())).trim();
		if (path.startsWith(PREFIX)) {
			path = path.substring(PREFIX.length());
		}
		if (path.isBlank()) {
			throw McpException.invalidParams("The URI contains no path: " + uri);
		}
		return path.replace('\\', '/');
	}

	private static String decode(String uri, String encoded) {
		try {
			// URLDecoder reads '+' as a space, which is right for forms but not for paths
			return URLDecoder.decode(encoded.replace("+", "%2B"), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			throw McpException.invalidParams("Malformed URI: " + uri);
		}
	}
}
