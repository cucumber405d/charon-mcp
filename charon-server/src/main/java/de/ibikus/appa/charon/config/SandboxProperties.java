
package de.ibikus.appa.charon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.util.List;

/**
 * Konfigurationseigenschaften für den Sandbox-Bereich.
 * <p>
 * Bindet Werte mit dem Präfix {@code mcp.sandbox} aus der
 * Anwendungskonfiguration.
 */
@ConfigurationProperties(prefix = "mcp.sandbox")
@Validated
public class SandboxProperties {

	/**
	 * Wurzelverzeichnis der Sandbox.
	 */
	@NotNull
	private Path root;

	/**
	 * Maximale Dateigröße in Bytes.
	 */
	@Min(1)
	private long maxFileSizeBytes;

	/**
	 * Erlaubte Dateiendungen (z.B. "txt", "csv").
	 */
	@NotEmpty
	private List<String> allowedExtensions;

	public Path getRoot() {
		return root;
	}

	public void setRoot(Path root) {
		this.root = root;
	}

	public long getMaxFileSizeBytes() {
		return maxFileSizeBytes;
	}

	public void setMaxFileSizeBytes(long maxFileSizeBytes) {
		this.maxFileSizeBytes = maxFileSizeBytes;
	}

	public List<String> getAllowedExtensions() {
		return allowedExtensions;
	}

	public void setAllowedExtensions(List<String> allowedExtensions) {
		this.allowedExtensions = allowedExtensions;
	}
}
