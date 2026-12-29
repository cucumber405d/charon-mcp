package de.ibikus.appa.charon.capability.fs;

import java.time.Instant;

/**
 * A file or directory.
 *
 * @param path starts with the name of the root; directories end with {@code /}
 */
record FileEntry(String path, String name, boolean directory, long size, Instant lastModified) {

	String mimeType() {
		return directory ? "inode/directory" : MimeTypes.ofName(name);
	}
}
