package de.ibikus.appa.charon.capability.fs;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.sandbox.FileInfo;
import de.ibikus.appa.charon.sandbox.SandboxAccessException;
import de.ibikus.appa.charon.sandbox.SandboxFileException;
import de.ibikus.appa.charon.sandbox.SandboxService;

/**
 * Completes sandbox paths one directory level at a time: for the template <code>mcp://fs/{path}</code> and for the
 * prompt arguments that {@link FsArgumentResolver} understands as paths.
 */
@Component
class FsPathCompletion implements CompletionProvider {

	private static final Set<String> PROMPT_ARGUMENTS = Set.of("path", "listPath");

	private final SandboxService sandbox;

	FsPathCompletion(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(FsScopes.READ);
	}

	@Override
	public List<String> complete(CompletionRequest request) {
		boolean isPath = switch (request.reference()) {
		case CompletionRequest.Prompt prompt -> PROMPT_ARGUMENTS.contains(request.argument());
		case CompletionRequest.ResourceTemplate template -> template.uriTemplate().startsWith(FsUris.PREFIX)
				&& request.argument().equals("path");
		};
		return isPath ? paths(request.value()) : List.of();
	}

	private List<String> paths(String typed) {
		int slash = typed.lastIndexOf('/');
		String directory = slash < 0 ? "." : typed.substring(0, slash + 1);
		try {
			return sandbox.listFiles(directory).stream().map(FileInfo::getPath)
					.filter(path -> path.regionMatches(true, 0, typed, 0, typed.length())).sorted().toList();
		} catch (SandboxFileException | SandboxAccessException e) {
			return List.of();
		}
	}
}
