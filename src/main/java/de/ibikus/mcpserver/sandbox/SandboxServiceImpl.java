package de.ibikus.mcpserver.sandbox;

import de.ibikus.mcpserver.config.SandboxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Service für Dateioperationen innerhalb der Sandbox.
 */
@Service
public class SandboxServiceImpl implements SandboxService {

	private static final Logger log = LoggerFactory.getLogger(SandboxServiceImpl.class);

	private final SandboxPathResolver pathResolver;
	private final long maxFileSizeBytes;
	private final SandboxProperties sandboxProperties;
	
	public SandboxServiceImpl(SandboxPathResolver pathResolver, SandboxProperties properties) {
		this.pathResolver = pathResolver;
		this.sandboxProperties = properties;
		this.maxFileSizeBytes = properties.getMaxFileSizeBytes();
	}

	/**
	 * Listet alle Dateien und Verzeichnisse im angegebenen Sandbox-Pfad auf.
	 */
	public List<FileInfo> listFiles(String path) {
	    Path dir = pathResolver.resolve(path);
	    log.info("Listing directory: {}", dir);

	    if (!Files.isDirectory(dir)) {
	        throw new IllegalArgumentException("Path is not a directory: " + dir);
	    }

	    Path root = sandboxProperties.getRoot().normalize();

	    List<FileInfo> result = new ArrayList<>();
	    try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
	        for (Path entry : stream) {
	            FileInfo info = FileInfo.fromPath(entry);

	            Path rel = root.relativize(entry.normalize()).normalize();
	            String relStr = rel.toString().replace('\\', '/');

	            if (info.isDirectory() && !relStr.endsWith("/")) {
	                relStr = relStr + "/";
	            }

	            info.setPath(relStr);
	            result.add(info);
	        }
	    } catch (IOException e) {
	        throw new RuntimeException("Fehler beim Auflisten des Verzeichnisses: " + dir, e);
	    }

	    return result;
	}



	/**
	 * Liest den Inhalt einer Datei als UTF-8-String.
	 */
	public String readFile(String path) {
		Path file = pathResolver.resolve(path);
		log.info("Reading file: {}", file);
		try {
			if (!Files.isRegularFile(file)) {
			    throw new IllegalArgumentException("Path is not a file: " + file);
			}
			long size = Files.size(file);
			if (size > maxFileSizeBytes) {
				throw new SecurityException("Datei überschreitet die maximale Größe: " + size);
			}
			return Files.readString(file, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException("Fehler beim Lesen der Datei: " + file, e);
		}
	}

	/**
	 * Überschreibt eine Datei atomar mit dem angegebenen Inhalt (UTF-8).
	 */
	public void writeFile(String path, String content) {
		Path file = pathResolver.resolve(path);
		log.info("Writing file: {}", file);
		byte[] data = content.getBytes(StandardCharsets.UTF_8);
		if (data.length > maxFileSizeBytes) {
			throw new SecurityException("Inhalt überschreitet die maximale Dateigröße: " + data.length);
		}
		try {
			Path tempFile = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
			Files.write(tempFile, data, StandardOpenOption.TRUNCATE_EXISTING);
			Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new RuntimeException("Fehler beim Schreiben der Datei: " + file, e);
		}
	}

	/**
	 * Erstellt eine neue Datei atomar mit dem angegebenen Inhalt (UTF-8).
	 */
	public void createFile(String path, String content) {
		Path file = pathResolver.resolve(path);
		log.info("Creating file: {}", file);
		if (Files.exists(file)) {
			throw new IllegalStateException("Datei existiert bereits: " + file);
		}
		byte[] data = content.getBytes(StandardCharsets.UTF_8);
		if (data.length > maxFileSizeBytes) {
			throw new SecurityException("Inhalt überschreitet die maximale Dateigröße: " + data.length);
		}
		try {
			Path tempFile = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
			Files.write(tempFile, data, StandardOpenOption.TRUNCATE_EXISTING);
			Files.move(tempFile, file, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new RuntimeException("Fehler beim Erstellen der Datei: " + file, e);
		}
	}

	/**
	 * Löscht eine Datei.
	 */
	public void deleteFile(String path) {
		Path file = pathResolver.resolve(path);
		log.info("Deleting file: {}", file);
		try {
			if (!Files.exists(file)) {
			    throw new IllegalStateException("Datei existiert nicht: " + file);
			}
			Files.delete(file);
		} catch (IOException e) {
			throw new RuntimeException("Fehler beim Löschen der Datei: " + file, e);
		}
	}

}
