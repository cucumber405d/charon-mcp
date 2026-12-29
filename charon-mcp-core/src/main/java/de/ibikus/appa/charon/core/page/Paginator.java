package de.ibikus.appa.charon.core.page;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import de.ibikus.appa.charon.api.error.McpException;

/**
 * Cursor pagination over lists with a unique key. Items are sorted by key and the cursor holds the last key
 * of the page, so entries that appear or disappear between two requests do not shift the following page.
 */
public final class Paginator {

	private final int pageSize;

	public Paginator(int pageSize) {
		if (pageSize < 1) {
			throw new IllegalArgumentException("Page size must be positive: " + pageSize);
		}
		this.pageSize = pageSize;
	}

	/** @param nextCursor {@code null} on the last page */
	public record Page<T>(List<T> items, String nextCursor) {
	}

	/** @param cursor opaque cursor of the previous page; {@code null} for the first page */
	public <T> Page<T> page(List<T> items, Function<T, String> key, String cursor) {
		String after = cursor == null ? null : decode(cursor);
		List<T> rest = items.stream()
				.filter(item -> after == null || key.apply(item).compareTo(after) > 0)
				.sorted(Comparator.comparing(key))
				.toList();
		if (rest.size() <= pageSize) {
			return new Page<>(rest, null);
		}
		List<T> page = List.copyOf(rest.subList(0, pageSize));
		return new Page<>(page, encode(key.apply(page.getLast())));
	}

	private static String encode(String key) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(("k:" + key).getBytes(StandardCharsets.UTF_8));
	}

	private static String decode(String cursor) {
		try {
			String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			if (decoded.startsWith("k:")) {
				return decoded.substring(2);
			}
		} catch (IllegalArgumentException e) {
			// not Base64: reported below
		}
		throw McpException.invalidParams("Invalid cursor");
	}
}
