package de.ibikus.appa.charon.capability.fs;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Which files clients may use.
 *
 * @param enabled           {@code false} switches the whole capability off
 * @param roots             the released directories by name; the name is the first part of every path and URI
 * @param maxFileSize       larger files are neither read nor written
 * @param allowedExtensions file types that may be read and written; an empty list allows no files
 * @param watch             whether clients are told about changes of the files
 */
@ConfigurationProperties(prefix = "charon.capabilities.fs")
public record FsProperties(@DefaultValue("true") boolean enabled, @DefaultValue Map<String, Root> roots,
		@DefaultValue("10MB") DataSize maxFileSize, @DefaultValue({ "txt", "md", "json" }) Set<String> allowedExtensions,
		@DefaultValue("true") boolean watch) {

	/**
	 * @param path     the directory; it must exist
	 * @param writable whether files may be created, changed, moved and deleted
	 */
	public record Root(Path path, @DefaultValue("false") boolean writable) {
	}
}
