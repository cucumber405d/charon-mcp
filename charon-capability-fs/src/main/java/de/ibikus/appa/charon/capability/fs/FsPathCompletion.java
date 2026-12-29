package de.ibikus.appa.charon.capability.fs;

import java.util.List;
import java.util.Set;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.completion.CompletionRequest;

/**
 * Completes paths one directory level at a time: for the template {@link FsUris#TEMPLATE} and for the prompt
 * arguments that {@link FsArgumentResolver} understands as paths.
 */
class FsPathCompletion implements CompletionProvider {

	private static final Set<String> PROMPT_ARGUMENTS = Set.of("path", "listPath");

	private final FileStore files;

	FsPathCompletion(FileStore files) {
		this.files = files;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(FsScopes.READ);
	}

	@Override
	public List<String> complete(CompletionRequest request) {
		boolean isPath = switch (request.reference()) {
		case CompletionRequest.Prompt prompt -> PROMPT_ARGUMENTS.contains(request.argument());
		case CompletionRequest.ResourceTemplate template -> template.uriTemplate().equals(FsUris.TEMPLATE)
				&& request.argument().equals("path");
		};
		return isPath ? paths(request.value()) : List.of();
	}

	private List<String> paths(String typed) {
		int slash = typed.lastIndexOf('/');
		String directory = slash < 0 ? "." : typed.substring(0, slash + 1);
		try {
			return files.list(directory).stream().map(FileEntry::path)
					.filter(path -> path.regionMatches(true, 0, typed, 0, typed.length())).sorted().toList();
		} catch (FsException e) {
			return List.of();
		}
	}
}
