package de.ibikus.appa.charon.capability.fs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * {@code fs.search}: finds files by name and content. Text is searched literally; regular expressions from outside
 * could block the server.
 */
final class SearchTool extends FsTool<SearchTool.Input, SearchTool.Output> {

	private static final int DEFAULT_RESULTS = 50;
	private static final int SNIPPET = 200;
	private static final int PROGRESS_EVERY = 100;

	record Input(@JsonPropertyDescription(DIRECTORY + ". Default: all roots") String path,
			@Size(max = 200) @JsonPropertyDescription("Pattern for the path below the directory: * and ? stay in one directory, "
					+ "** crosses directories, e.g. 'docs/**/*.md'. Without '/' it applies to the file name. Default: all files") String glob,
			@Size(min = 1, max = 200) @JsonPropertyDescription("Text to find in the files, ignoring case") String text,
			@Min(1) @Max(200) @JsonPropertyDescription("Maximum number of matches, default 50") Integer maxResults) {
	}

	/** @param line number of the line that contains the text, counted from 1; only for a search with text */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Match(String path, String uri, Integer line, String snippet) {
	}

	/** @param truncated whether there may be more matches */
	record Output(List<Match> matches, boolean truncated) {
	}

	SearchTool(FileStore files) {
		super(files, new ToolDescriptor("fs.search", "Search files",
				"Finds files by name pattern, by text in their content, or both.", RiskLevel.READ)
				.requiring(FsScopes.READ), Input.class, Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		String directory = input.path() == null ? "." : input.path();
		int limit = input.maxResults() == null ? DEFAULT_RESULTS : input.maxResults();
		int prefix = FileStore.isTop(directory) ? 0 : files.stat(directory).path().length();
		String needle = input.text() == null ? null : input.text().toLowerCase(Locale.ROOT);
		List<Match> matches = new ArrayList<>();
		int[] visited = { 0 };
		files.walk(directory, file -> {
			context.cancellation().throwIfCancelled();
			if (++visited[0] % PROGRESS_EVERY == 0) {
				context.progress().report(visited[0], null, visited[0] + " files searched");
			}
			if (input.glob() == null || Glob.matches(input.glob(), file.path().substring(prefix))) {
				if (needle == null) {
					matches.add(new Match(file.path(), FsUris.toUri(file.path()), null, null));
				} else {
					addLines(file, needle, limit + 1 - matches.size(), matches);
				}
			}
			return matches.size() <= limit;
		});
		boolean truncated = matches.size() > limit;
		return ToolResult.of(new Output(truncated ? List.copyOf(matches.subList(0, limit)) : matches, truncated));
	}

	private void addLines(FileEntry file, String needle, int limit, List<Match> matches) {
		String text;
		try {
			text = files.readText(file.path());
		} catch (FsException e) {
			// Binary, too large, or deleted in the meantime
			return;
		}
		int number = 0;
		int found = 0;
		for (String line : (Iterable<String>) text.lines()::iterator) {
			number++;
			int position = line.toLowerCase(Locale.ROOT).indexOf(needle);
			if (position >= 0) {
				matches.add(new Match(file.path(), FsUris.toUri(file.path()), number, snippet(line, position)));
				if (++found == limit) {
					return;
				}
			}
		}
	}

	/** A long line is cut around the match. */
	private static String snippet(String line, int position) {
		int start = line.length() <= SNIPPET ? 0 : Math.clamp(position - SNIPPET / 4, 0, line.length() - SNIPPET);
		return line.substring(start, Math.min(line.length(), start + SNIPPET)).strip();
	}
}
