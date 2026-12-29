package de.ibikus.appa.charon.capability.fs;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceAnnotations;
import de.ibikus.appa.charon.api.resource.ResourceChangeListener;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;

/** The files of all roots as resources: text as text, everything else as binary data. */
final class FsResourceProvider implements ResourceProvider {

	private static final Logger log = LoggerFactory.getLogger(FsResourceProvider.class);
	/** More files are not listed; they can be read, searched and listed by directory. */
	static final int MAX_LISTED = 1000;

	private final FileStore files;
	private final FsWatcher watcher;

	/** @param watcher {@code null} if changes are not watched */
	FsResourceProvider(FileStore files, FsWatcher watcher) {
		this.files = files;
		this.watcher = watcher;
	}

	@Override
	public String uriPrefix() {
		return FsUris.PREFIX;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(FsScopes.READ);
	}

	@Override
	public List<ResourceDescriptor> list() {
		List<ResourceDescriptor> resources = new ArrayList<>();
		files.walk(".", file -> {
			resources.add(new ResourceDescriptor(FsUris.toUri(file.path()), file.path(), file.name(), null,
					file.mimeType(), file.size(), ResourceAnnotations.modified(file.lastModified())));
			return resources.size() < MAX_LISTED;
		});
		if (resources.size() == MAX_LISTED) {
			log.debug("resources/list shows only the first {} files", MAX_LISTED);
		}
		return resources;
	}

	@Override
	public List<ResourceTemplate> templates() {
		return List.of(new ResourceTemplate(FsUris.TEMPLATE, "file", "File",
				"A file. The path starts with the name of a root, e.g. sandbox/docs/cv.md.", null));
	}

	@Override
	public List<ResourceContents> read(String uri) {
		String path = FsUris.toPath(uri);
		try {
			byte[] data = files.read(path);
			return List.of(MimeTypes.text(data)
					.map(text -> ResourceContents.text(uri, MimeTypes.ofText(path), text))
					.orElseGet(() -> ResourceContents.blob(uri, MimeTypes.ofName(path), data)));
		} catch (FsNotFoundException e) {
			throw McpException.resourceNotFound(uri);
		}
	}

	@Override
	public boolean reportsChanges() {
		return watcher != null;
	}

	@Override
	public void onChange(ResourceChangeListener listener) {
		if (watcher != null) {
			watcher.addListener(listener);
		}
	}

	@Override
	public String canonicalUri(String uri) {
		return FsUris.toUri(FsUris.toPath(uri));
	}
}
