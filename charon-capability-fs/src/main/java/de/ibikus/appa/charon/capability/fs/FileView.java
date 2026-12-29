package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A file or directory in the result of a tool.
 *
 * @param size         in bytes, only for files
 * @param lastModified ISO 8601, UTC
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record FileView(String path, String name, boolean directory, Long size, String mimeType, String lastModified,
		String uri) {

	static FileView of(FileEntry file) {
		return new FileView(file.path(), file.name(), file.directory(), file.directory() ? null : file.size(),
				file.mimeType(), file.lastModified().toString(), FsUris.toUri(file.path()));
	}
}
