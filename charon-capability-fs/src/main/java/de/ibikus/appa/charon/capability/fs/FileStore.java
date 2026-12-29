package de.ibikus.appa.charon.capability.fs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * File operations inside the roots. A path is {@code <root>/<path in it>}; {@code .} stands for the list of roots.
 * <p>
 * Every operation on a file checks the path ({@link FsRoot}), the file extension and the size limit, a changing one
 * also whether the root is writable. Messages name only the client's path; server paths and file contents are not
 * logged above DEBUG and never returned.
 */
class FileStore {

	private static final Logger log = LoggerFactory.getLogger(FileStore.class);
	private static final String TEMPORARY = ".charon-";

	private record Location(FsRoot root, Path file) {
	}

	private final Map<String, FsRoot> roots = new LinkedHashMap<>();
	private final long maxFileSize;
	private final Set<String> allowedExtensions;

	FileStore(Collection<FsRoot> roots, long maxFileSize, Collection<String> allowedExtensions) {
		roots.forEach(root -> this.roots.put(root.name(), root));
		this.maxFileSize = maxFileSize;
		this.allowedExtensions = allowedExtensions.stream().map(e -> e.trim().toLowerCase(Locale.ROOT))
				.map(e -> e.startsWith(".") ? e.substring(1) : e).collect(Collectors.toUnmodifiableSet());
	}

	static FileStore of(FsProperties properties) {
		return new FileStore(
				properties.roots().entrySet().stream()
						.map(root -> new FsRoot(root.getKey(), root.getValue().path(), root.getValue().writable())).toList(),
				properties.maxFileSize().toBytes(), properties.allowedExtensions());
	}

	Collection<FsRoot> roots() {
		return roots.values();
	}

	/** Entries of one directory, sorted by path. Links that lead out of the root are left out. */
	List<FileEntry> list(String path) {
		if (isTop(path)) {
			return roots.values().stream().filter(FsRoot::isAvailable).map(root -> entry(root, root.realPath())).toList();
		}
		Location directory = locate(path);
		if (!Files.isDirectory(directory.file())) {
			throw new FsNotFoundException("Not a directory: " + path);
		}
		FsRoot root = directory.root();
		Path real = root.realPath();
		List<FileEntry> entries = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory.file())) {
			for (Path child : stream) {
				if (isTemporary(child)) {
					continue;
				}
				try {
					root.resolve(real.relativize(child).toString());
					entries.add(entry(root, child));
				} catch (FsException e) {
					log.debug("Left out of the listing: {}", e.getMessage());
				}
			}
		} catch (IOException e) {
			throw new FsException("Could not list directory: " + path, e);
		}
		entries.sort((a, b) -> a.path().compareTo(b.path()));
		return entries;
	}

	FileEntry stat(String path) {
		Location location = locate(path);
		if (!Files.exists(location.file())) {
			throw new FsNotFoundException("File not found: " + path);
		}
		return entry(location.root(), location.file());
	}

	byte[] read(String path) {
		Path file = existingFile(path, false).file();
		try {
			if (Files.size(file) > maxFileSize) {
				throw new FsAccessException("File is larger than the allowed " + maxFileSize + " bytes: " + path);
			}
			return Files.readAllBytes(file);
		} catch (IOException e) {
			throw new FsException("Could not read file: " + path, e);
		}
	}

	String readText(String path) {
		return MimeTypes.text(read(path)).orElseThrow(() -> new FsException("File is not UTF-8 text: " + path));
	}

	void create(String path, String content) {
		Path file = newFile(path);
		write(path, file, content, false);
	}

	/** Replaces the content of an existing file. */
	void write(String path, String content) {
		write(path, existingFile(path, true).file(), content, true);
	}

	void delete(String path) {
		Path file = existingFile(path, true).file();
		try {
			Files.delete(file);
		} catch (IOException e) {
			throw new FsException("Could not delete file: " + path, e);
		}
	}

	/** Moves or renames a file, also into another root; never overwrites. */
	void move(String from, String to) {
		Path source = existingFile(from, true).file();
		Path target = newFile(to);
		try {
			Files.move(source, target);
		} catch (FileAlreadyExistsException e) {
			throw new FsException("File already exists: " + to, e);
		} catch (IOException e) {
			throw new FsException("Could not move " + from + " to " + to, e);
		}
	}

	/**
	 * Visits all files of an allowed type below a directory, without following links.
	 *
	 * @param visitor returns {@code false} to stop
	 */
	void walk(String path, Predicate<FileEntry> visitor) {
		if (isTop(path)) {
			for (FsRoot root : roots.values()) {
				if (root.isAvailable() && !walk(root, root.realPath(), visitor)) {
					return;
				}
			}
			return;
		}
		Location start = locate(path);
		if (!Files.isDirectory(start.file())) {
			throw new FsNotFoundException("Not a directory: " + path);
		}
		walk(start.root(), start.file(), visitor);
	}

	private boolean walk(FsRoot root, Path start, Predicate<FileEntry> visitor) {
		boolean[] goOn = { true };
		Path real = root.realPath();
		try {
			Files.walkFileTree(start, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
					if (attributes.isRegularFile() && isAllowed(file)) {
						goOn[0] = visitor.test(entry(root, real, file, attributes));
					}
					return goOn[0] ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path file, IOException e) {
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path directory, IOException e) {
					return FileVisitResult.CONTINUE;
				}
			});
		} catch (IOException e) {
			throw new FsException("Could not read the root '" + root.name() + "'", e);
		}
		return goOn[0];
	}

	/** Whether clients can read files of this name. */
	boolean isAllowed(Path file) {
		String extension = MimeTypes.extension(file.getFileName().toString());
		return !isTemporary(file) && !extension.isEmpty() && allowedExtensions.contains(extension);
	}

	static boolean isTemporary(Path file) {
		return file.getFileName() != null && file.getFileName().toString().startsWith(TEMPORARY);
	}

	static boolean isTop(String path) {
		return path.isBlank() || path.equals(".") || path.equals("./");
	}

	private Location locate(String path) {
		String normalized = path.replace('\\', '/');
		if (normalized.startsWith("./")) {
			normalized = normalized.substring(2);
		}
		if (normalized.startsWith("/")) {
			throw new FsAccessException("Absolute paths are not allowed: " + path);
		}
		int slash = normalized.indexOf('/');
		String name = slash < 0 ? normalized : normalized.substring(0, slash);
		FsRoot root = roots.get(name);
		if (root == null) {
			throw new FsNotFoundException(
					"A path must start with one of the roots " + String.join(", ", roots.keySet()) + ": " + path);
		}
		String relative = slash < 0 ? "" : normalized.substring(slash + 1);
		return new Location(root, root.resolve(relative.isEmpty() ? "." : relative));
	}

	private Location locateFile(String path, boolean toChange) {
		Location location = locate(path);
		if (toChange && !location.root().writable()) {
			throw new FsAccessException("The root '" + location.root().name() + "' is read-only: " + path);
		}
		if (!isAllowed(location.file())) {
			throw new FsAccessException("File type is not allowed: " + path);
		}
		return location;
	}

	private Location existingFile(String path, boolean toChange) {
		Location location = locateFile(path, toChange);
		if (!Files.isRegularFile(location.file())) {
			throw new FsNotFoundException("File not found: " + path);
		}
		return location;
	}

	private Path newFile(String path) {
		Path file = locateFile(path, true).file();
		if (Files.exists(file)) {
			throw new FsException("File already exists: " + path);
		}
		if (!Files.isDirectory(file.getParent())) {
			throw new FsException("Parent directory does not exist: " + path);
		}
		return file;
	}

	private void write(String path, Path file, String content, boolean replace) {
		byte[] data = content.getBytes(StandardCharsets.UTF_8);
		if (data.length > maxFileSize) {
			throw new FsAccessException("Content is larger than the allowed " + maxFileSize + " bytes: " + path);
		}
		Path temporary = null;
		try {
			temporary = Files.createTempFile(file.getParent(), TEMPORARY, ".tmp");
			Files.write(temporary, data);
			if (replace) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} else {
				Files.move(temporary, file);
			}
		} catch (FileAlreadyExistsException e) {
			throw new FsException("File already exists: " + path, e);
		} catch (IOException e) {
			throw new FsException("Could not write file: " + path, e);
		} finally {
			deleteQuietly(temporary);
		}
	}

	private static void deleteQuietly(Path temporary) {
		try {
			if (temporary != null) {
				Files.deleteIfExists(temporary);
			}
		} catch (IOException e) {
			log.warn("Could not delete a temporary file: {}", e.getClass().getSimpleName());
		}
	}

	private static FileEntry entry(FsRoot root, Path file) {
		try {
			return entry(root, root.realPath(), file, Files.readAttributes(file, BasicFileAttributes.class));
		} catch (IOException e) {
			throw new FsException("Could not read the attributes of a file in '" + root.name() + "'", e);
		}
	}

	private static FileEntry entry(FsRoot root, Path real, Path file, BasicFileAttributes attributes) {
		boolean directory = attributes.isDirectory();
		boolean top = file.equals(real);
		String path = top ? root.name() : root.name() + "/" + real.relativize(file).toString().replace('\\', '/');
		return new FileEntry(directory ? path + "/" : path, top ? root.name() : file.getFileName().toString(), directory,
				directory ? 0 : attributes.size(), attributes.lastModifiedTime().toInstant());
	}
}
