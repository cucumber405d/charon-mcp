package de.ibikus.appa.charon.sandbox;

import java.util.List;

/**
 * File operations inside the sandbox. Paths are relative to the sandbox root.
 * <p>
 * Failures are reported as {@link SandboxAccessException} (outside the sandbox, forbidden file type,
 * too large) or {@link SandboxFileException} (missing file, file exists, not text, I/O error). Both carry
 * messages that are safe to show to the client.
 */
public interface SandboxService {

	String readFile(String relativePath);

	void writeFile(String relativePath, String content);

	void createFile(String relativePath, String content);

	void deleteFile(String relativePath);

	List<FileInfo> listFiles(String relativePath);
}
