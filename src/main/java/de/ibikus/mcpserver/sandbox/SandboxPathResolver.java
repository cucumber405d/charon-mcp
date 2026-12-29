package de.ibikus.mcpserver.sandbox;

import de.ibikus.mcpserver.config.SandboxProperties;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.stereotype.Component;

/**
 * Komponente zur sicheren Auflösung von Pfaden innerhalb des
 * Sandbox-Verzeichnisses.
 * <p>
 * Diese Klasse stellt eine Methode bereit, um einen relativen Pfad sicher gegen
 * das konfigurierte Sandbox-Wurzelverzeichnis aufzulösen. Dabei werden folgende
 * Regeln beachtet:
 * <ul>
 * <li>Der Pfad wird gegen das Sandbox-Root-Verzeichnis aufgelöst.</li>
 * <li>Der resultierende Pfad wird normalisiert.</li>
 * <li>Absolute Pfade werden abgelehnt.</li>
 * <li>Pfade, die außerhalb des Sandbox-Verzeichnisses liegen (z.B. durch
 * Pfad-Traversal), werden abgelehnt.</li>
 * <li>Bei Regelverstößen wird eine {@link SecurityException} geworfen.</li>
 * </ul>
 */
@Component
public class SandboxPathResolver {
	private final SandboxProperties sandboxProperties;

	/**
	 * Erstellt einen neuen SandboxPathResolver mit den angegebenen
	 * Sandbox-Eigenschaften.
	 *
	 * @param sandboxProperties die Konfigurationseigenschaften der Sandbox
	 */
	public SandboxPathResolver(SandboxProperties sandboxProperties) {
		this.sandboxProperties = sandboxProperties;
	}

	/**
	 * Löst den angegebenen relativen Pfad gegen das Sandbox-Wurzelverzeichnis auf.
	 * <p>
	 * Der Pfad wird normalisiert und überprüft, ob er innerhalb des
	 * Sandbox-Verzeichnisses bleibt. Absolute Pfade oder Pfade, die außerhalb der
	 * Sandbox liegen, führen zu einer SecurityException.
	 *
	 * @param relativePath der relative Pfad innerhalb der Sandbox
	 * @return der aufgelöste und normalisierte Pfad innerhalb der Sandbox
	 * @throws SecurityException wenn der Pfad absolut ist oder außerhalb der
	 *                           Sandbox liegt
	 */
	public Path resolve(String relativePath) {

		if (relativePath == null || relativePath.isBlank()) {
			throw new IllegalArgumentException("Path must not be null or empty");
		}

		// Проверка ВХОДНОГО пути
		Path inputPath = Paths.get(relativePath);

		if (inputPath.isAbsolute()) {
			throw new SecurityException("Absolute paths are not allowed: " + relativePath);
		}

		Path rootPath = sandboxProperties.getRoot().toAbsolutePath().normalize();

		// Разрешаем путь относительно sandbox root
		Path resolvedPath = rootPath.resolve(inputPath).normalize();

		// Защита от path traversal
		if (!resolvedPath.startsWith(rootPath)) {
			throw new SecurityException("Path traversal outside the sandbox is not allowed: " + relativePath);
		}

		return resolvedPath;
	}
}
