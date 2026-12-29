package de.ibikus.appa.charon.sandbox;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import de.ibikus.appa.charon.config.SandboxProperties;

/**
 * File operations inside the sandbox root.
 * <p>
 * Every operation on a file checks the path ({@link SandboxPathResolver}), the file extension against
 * {@code mcp.sandbox.allowed-extensions} (an empty list allows no files) and the size limit. Messages name
 * only the client's relative path; server paths and file contents are not logged above DEBUG and never
 * returned.
 */
@Service
public class SandboxServiceImpl implements SandboxService {

	private static final Logger log = LoggerFactory.getLogger(SandboxServiceImpl.class);

	private final SandboxPathResolver pathResolver;
	private final long maxFileSizeBytes;
	private final Set<String> allowedExtensions;

	public SandboxServiceImpl(SandboxPathResolver pathResolver, SandboxProperties properties) {
		this.pathResolver = pathResolver;
		this.maxFileSizeBytes = properties.getMaxFileSizeBytes();
		List<String> extensions = properties.getAllowedExtensions() == null ? List.of() : properties.getAllowedExtensions();
		this.allowedExtensions = extensions.stream()
				.map(e -> e.trim().toLowerCase(Locale.ROOT))
				.map(e -> e.startsWith(".") ? e.substring(1) : e)
				.collect(Collectors.toUnmodifiableSet());
	}

	@Override
	public List<FileInfo> listFiles(String path) {
		Path dir = pathResolver.resolve(path);
		log.debug("Listing directory: {}", path);
		if (!Files.isDirectory(dir)) {
			throw new SandboxFileException("Not a directory: " + path);
		}
		Path root = pathResolver.root();
		List<FileInfo> result = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
			for (Path entry : stream) {
				FileInfo info = FileInfo.fromPath(entry);
				String relStr = root.relativize(entry).toString().replace('\\', '/');
				if (info.isDirectory() && !relStr.endsWith("/")) {
					relStr = relStr + "/";
				}
				info.setPath(relStr);
				result.add(info);
			}
		} catch (IOException e) {
			throw new SandboxFileException("Could not list directory: " + path, e);
		}
		return result;
	}

	@Override
	public String readFile(String path) {
		Path file = resolveFile(path);
		log.debug("Reading file: {}", path);
		if (!Files.isRegularFile(file)) {
			throw new SandboxFileException("File not found: " + path);
		}
		try {
			long size = Files.size(file);
			if (size > maxFileSizeBytes) {
				throw new SandboxAccessException("File is larger than the allowed " + maxFileSizeBytes + " bytes: " + path);
			}
			byte[] bytes = Files.readAllBytes(file);
			return StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(bytes))
					.toString();
		} catch (CharacterCodingException e) {
			throw new SandboxFileException("File is not UTF-8 text: " + path, e);
		} catch (IOException e) {
			throw new SandboxFileException("Could not read file: " + path, e);
		}
	}

	@Override
	public void writeFile(String path, String content) {
		Path file = resolveFile(path);
		log.debug("Writing file: {}", path);
		if (!Files.isRegularFile(file)) {
			throw new SandboxFileException("File not found: " + path);
		}
		writeAtomically(path, file, content, true);
	}

	@Override
	public void createFile(String path, String content) {
		Path file = resolveFile(path);
		log.debug("Creating file: {}", path);
		if (Files.exists(file)) {
			throw new SandboxFileException("File already exists: " + path);
		}
		if (file.getParent() == null || !Files.isDirectory(file.getParent())) {
			throw new SandboxFileException("Parent directory does not exist: " + path);
		}
		writeAtomically(path, file, content, false);
	}

	@Override
	public void deleteFile(String path) {
		Path file = resolveFile(path);
		log.debug("Deleting file: {}", path);
		if (!Files.isRegularFile(file)) {
			throw new SandboxFileException("File not found: " + path);
		}
		try {
			Files.delete(file);
		} catch (IOException e) {
			throw new SandboxFileException("Could not delete file: " + path, e);
		}
	}

	/** Resolves the path and checks that its extension is on the allow-list. */
	private Path resolveFile(String path) {
		Path file = pathResolver.resolve(path);
		String name = file.getFileName() == null ? "" : file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
		if (extension.isEmpty() || !allowedExtensions.contains(extension)) {
			throw new SandboxAccessException("File type is not allowed: " + path);
		}
		return file;
	}

	private void writeAtomically(String path, Path file, String content, boolean replace) {
		byte[] data = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
		if (data.length > maxFileSizeBytes) {
			throw new SandboxAccessException("Content is larger than the allowed " + maxFileSizeBytes + " bytes: " + path);
		}
		Path tempFile = null;
		try {
			tempFile = Files.createTempFile(file.getParent(), ".charon-", ".tmp");
			Files.write(tempFile, data);
			if (replace) {
				Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} else {
				Files.move(tempFile, file, StandardCopyOption.ATOMIC_MOVE);
			}
			tempFile = null;
		} catch (FileAlreadyExistsException e) {
			throw new SandboxFileException("File already exists: " + path, e);
		} catch (IOException e) {
			throw new SandboxFileException("Could not write file: " + path, e);
		} finally {
			if (tempFile != null) {
				try {
					Files.deleteIfExists(tempFile);
				} catch (IOException ignore) {
					// best effort
				}
			}
		}
	}
}
