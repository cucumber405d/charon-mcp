package de.ibikus.appa.charon.capability.mail;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.ibikus.appa.charon.api.error.McpException;

/** Resource URIs {@code mail://<folder>/<uid>}; the folder is percent-encoded, also its slashes. */
final class MailUris {

	static final String PREFIX = "mail://";
	static final String TEMPLATE = PREFIX + "{folder}/{uid}";

	private static final Pattern PATH = Pattern.compile("([^/]+)/([1-9]\\d{0,9})");

	record Address(String folder, long uid) {
	}

	private MailUris() {
	}

	static String toUri(String folder, long uid) {
		return PREFIX + URLEncoder.encode(folder, StandardCharsets.UTF_8).replace("+", "%20") + "/" + uid;
	}

	static Address parse(String uri) {
		Matcher path = PATH.matcher(uri.substring(PREFIX.length()));
		if (!path.matches()) {
			throw McpException.resourceNotFound(uri);
		}
		try {
			return new Address(URLDecoder.decode(path.group(1).replace("+", "%2B"), StandardCharsets.UTF_8),
					Long.parseLong(path.group(2)));
		} catch (IllegalArgumentException e) {
			throw McpException.invalidParams("Malformed URI: " + uri);
		}
	}
}
