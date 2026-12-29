package de.ibikus.appa.charon.sandbox;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.config.SandboxProperties;

/**
 * Turns a client-supplied relative path into a real path inside the sandbox root.
 * <p>
 * Checks, in this order:
 * <ol>
 * <li>the path is relative and lexically stays inside the root ({@code ..} is resolved first);</li>
 * <li>after resolving symbolic links, the real path still lies inside the real root. For a path that does
 * not exist yet (a new file) the nearest existing ancestor is checked, so a symlinked directory cannot be
 * used to create files outside the sandbox. Dangling links are rejected.</li>
 * </ol>
 * The returned path is built from real paths, so later file operations do not follow a link out of the
 * sandbox. A link that is swapped between this check and the file operation (TOCTOU) is not covered; the
 * sandbox root should not be writable by other users.
 */
@Component
public class SandboxPathResolver {

	private final SandboxProperties sandboxProperties;

	public SandboxPathResolver(SandboxProperties sandboxProperties) {
		this.sandboxProperties = sandboxProperties;
	}

	/** The real (absolute, symlink-free) path of the sandbox root. */
	public Path root() {
		Path configured = sandboxProperties.getRoot().toAbsolutePath().normalize();
		try {
			return configured.toRealPath();
		} catch (IOException e) {
			throw new IllegalStateException("Sandbox root does not exist or is not accessible: " + configured, e);
		}
	}

	public Path resolve(String relativePath) {
		if (relativePath == null || relativePath.isBlank()) {
			throw new IllegalArgumentException("Path must not be null or empty");
		}
		Path inputPath;
		try {
			inputPath = Path.of(relativePath);
		} catch (InvalidPathException e) {
			throw new SandboxAccessException("Invalid path: " + relativePath);
		}
		if (inputPath.isAbsolute() || inputPath.getRoot() != null) {
			throw new SandboxAccessException("Absolute paths are not allowed: " + relativePath);
		}

		Path root = root();
		Path candidate = root.resolve(inputPath).normalize();
		if (!candidate.startsWith(root)) {
			throw new SandboxAccessException("Path is outside the sandbox: " + relativePath);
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
			throw new SandboxAccessException("Path cannot be resolved inside the sandbox: " + relativePath);
		}
		if (!realExisting.startsWith(root)) {
			throw new SandboxAccessException("Path is outside the sandbox: " + relativePath);
		}
		return realExisting.resolve(existing.relativize(candidate)).normalize();
	}
}
