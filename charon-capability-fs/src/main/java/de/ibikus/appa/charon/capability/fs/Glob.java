package de.ibikus.appa.charon.capability.fs;

/**
 * Matches paths against a pattern with {@code *}, {@code ?} and {@code **}, ignoring case. The time grows only with
 * pattern length times path length; the globs of the JDK become regular expressions, which can take exponential time.
 */
final class Glob {

	private Glob() {
	}

	/** A pattern without {@code /} applies to the file name alone. */
	static boolean matches(String pattern, String path) {
		String subject = pattern.indexOf('/') < 0 ? path.substring(path.lastIndexOf('/') + 1) : path;
		int length = subject.length();
		// reachable[i]: the pattern read so far matches the first i characters
		boolean[] reachable = new boolean[length + 1];
		reachable[0] = true;
		int position = 0;
		while (position < pattern.length()) {
			boolean[] next = new boolean[length + 1];
			if (pattern.startsWith("**/", position)) {
				// No directory or any number of complete ones
				boolean open = false;
				for (int i = 0; i <= length; i++) {
					next[i] = reachable[i] || open && subject.charAt(i - 1) == '/';
					open |= reachable[i];
				}
				position += 3;
			} else if (pattern.startsWith("**", position)) {
				for (int i = 0; i <= length; i++) {
					next[i] = reachable[i] || i > 0 && next[i - 1];
				}
				position += 2;
			} else if (pattern.charAt(position) == '*') {
				for (int i = 0; i <= length; i++) {
					next[i] = reachable[i] || i > 0 && next[i - 1] && subject.charAt(i - 1) != '/';
				}
				position++;
			} else {
				char expected = pattern.charAt(position);
				for (int i = 1; i <= length; i++) {
					next[i] = reachable[i - 1] && matches(expected, subject.charAt(i - 1));
				}
				position++;
			}
			reachable = next;
		}
		return reachable[length];
	}

	private static boolean matches(char expected, char actual) {
		return expected == '?' ? actual != '/' : Character.toLowerCase(expected) == Character.toLowerCase(actual);
	}
}
