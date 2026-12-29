package de.ibikus.appa.charon.capability.fs;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;
import de.ibikus.appa.charon.sandbox.FileInfo;
import de.ibikus.appa.charon.sandbox.SandboxFileNotFoundException;
import de.ibikus.appa.charon.sandbox.SandboxService;

/** The files of the sandbox as resources. {@code resources/list} shows the entries of the root directory. */
@Component
class FsResourceProvider implements ResourceProvider {

	private final SandboxService sandbox;

	FsResourceProvider(SandboxService sandbox) {
		this.sandbox = sandbox;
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
		return list(".");
	}

	List<ResourceDescriptor> list(String directory) {
		return sandbox.listFiles(directory).stream().map(FsResourceProvider::descriptor).toList();
	}

	@Override
	public List<ResourceTemplate> templates() {
		return List.of(new ResourceTemplate(FsUris.PREFIX + "{path}", "sandbox-file", "Sandbox file",
				"A text file in the sandbox. {path} is relative to the sandbox root.", "text/plain"));
	}

	@Override
	public List<ResourceContents> read(String uri) {
		try {
			return List.of(ResourceContents.text(uri, "text/plain", readText(uri)));
		} catch (SandboxFileNotFoundException e) {
			throw McpException.resourceNotFound(uri);
		}
	}

	String readText(String uri) {
		return sandbox.readFile(FsUris.toPath(uri));
	}

	private static ResourceDescriptor descriptor(FileInfo file) {
		boolean directory = file.isDirectory();
		return new ResourceDescriptor(FsUris.toUri(file.getPath()), file.getName(), null,
				directory ? "Directory" : "File", directory ? "inode/directory" : "text/plain",
				directory || file.getSize() < 0 ? null : file.getSize());
	}
}
