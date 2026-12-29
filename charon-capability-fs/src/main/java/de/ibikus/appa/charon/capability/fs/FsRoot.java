package de.ibikus.appa.charon.capability.fs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * One released directory. Turns a path relative to it into a real path inside it.
 * <p>
 * Checks, in this order:
 * <ol>
 * <li>the path is relative and lexically stays inside the root ({@code ..} is resolved first);</li>
 * <li>after resolving symbolic links, the real path still lies inside the real root. For a path that does
 * not exist yet (a new file) the nearest existing ancestor is checked, so a symlinked directory cannot be
 * used to create files outside the root. Dangling links are rejected.</li>
 * </ol>
 * The returned path is built from real paths, so later file operations do not follow a link out of the
 * root. A link that is swapped between this check and the file operation (TOCTOU) is not covered; the
 * root should not be writable by other users.
 */
final class FsRoot {

	private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9-]{0,62}");

	private final String name;
	private final Path path;
	private final boolean writable;

	/** @param name first part of the client's paths and authority of the URIs */
	FsRoot(String name, Path path, boolean writable) {
		if (!NAME.matcher(name).matches()) {
			throw new IllegalArgumentException("Root names consist of a-z, 0-9 and '-': " + name);
		}
		this.name = name;
		this.path = path.toAbsolutePath().normalize();
		this.writable = writable;
	}

	String name() {
		return name;
	}

	boolean writable() {
		return writable;
	}

	/** The real (absolute, symlink-free) path of the directory. */
	Path realPath() {
		try {
			return path.toRealPath();
		} catch (IOException e) {
			throw new FsNotFoundException("The root '" + name + "' is not available", e);
		}
	}

	/** The directory as configured, for the log of the operator. */
	Path configuredPath() {
		return path;
	}

	boolean isAvailable() {
		return Files.isDirectory(path);
	}

	/** @param relativePath {@code .} for the directory itself */
	Path resolve(String relativePath) {
		Path inputPath;
		try {
			inputPath = Path.of(relativePath);
		} catch (InvalidPathException e) {
			throw new FsAccessException("Invalid path: " + relativePath);
		}
		if (inputPath.isAbsolute() || inputPath.getRoot() != null) {
			throw new FsAccessException("Absolute paths are not allowed: " + relativePath);
		}

		Path root = realPath();
		Path candidate = root.resolve(inputPath).normalize();
		if (!candidate.startsWith(root)) {
			throw new FsAccessException("Path is outside the root '" + name + "': " + relativePath);
		}

		// Nearest part of the path that exists (the path itself, or the closest existing parent directory)
		Path existing = candidate;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
			existing = existing.getParent();
		}
		Path realExisting;
		try {
			realExisting = existing.toRealPath();
		} catch (IOException e) {
			// a dangling symbolic link: its target does not exist
			throw new FsAccessException("Path cannot be resolved inside the root '" + name + "': " + relativePath);
		}
		if (!realExisting.startsWith(root)) {
			throw new FsAccessException("Path is outside the root '" + name + "': " + relativePath);
		}
		return realExisting.resolve(existing.relativize(candidate)).normalize();
	}
}
