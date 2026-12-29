package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.util.FileSystemUtils;

import de.ibikus.appa.charon.api.tool.CancellationToken;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.ProgressReporter;
import de.ibikus.appa.charon.api.tool.ToolContext;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the tools directly; two roots, "sandbox" is writable and "archive" is not. */
public class FilesSteps {

	private static final int MAX_FILE_SIZE = 10_000;
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Path base;
	private Map<String, McpTool<?, ?>> tools;
	private boolean cancelled;
	private JsonNode result;
	private RuntimeException failure;

	@Before
	public void createRoots() throws IOException {
		base = Files.createTempDirectory("charon-fs-");
		Files.createDirectories(base.resolve("sandbox"));
		Files.createDirectories(base.resolve("archive"));
		FileStore files = new FileStore(
				List.of(new FsRoot("sandbox", base.resolve("sandbox"), true),
						new FsRoot("archive", base.resolve("archive"), false)),
				MAX_FILE_SIZE, List.of("txt", "md", "pdf"));
		tools = Stream.<McpTool<?, ?>>of(new ListTool(files), new StatTool(files), new ReadTool(files),
				new SearchTool(files), new CreateTool(files), new WriteTool(files), new MoveTool(files),
				new DeleteTool(files)).collect(Collectors.toMap(tool -> tool.descriptor().name(), Function.identity()));
	}

	@After
	public void deleteRoots() throws IOException {
		FileSystemUtils.deleteRecursively(base);
	}

	@Given("the file {string} with {string}")
	public void theFile(String path, String content) throws IOException {
		Path file = base.resolve(path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, content.replace("\\n", "\n"));
	}

	@Given("the binary file {string}")
	public void theBinaryFile(String path) throws IOException {
		Files.write(base.resolve(path), new byte[] { '%', 'P', 'D', 'F', 0, (byte) 0xFF });
	}

	@Given("the link {string} to a directory outside with the file {string}")
	public void theLink(String link, String file) throws IOException {
		Path outside = Files.createDirectories(base.resolve("outside"));
		Files.writeString(outside.resolve(file), "TOP SECRET");
		Symlinks.createOrSkip(base.resolve(link), outside);
	}

	@Given("the client has cancelled the call")
	public void theClientHasCancelled() {
		cancelled = true;
	}

	@When("the client calls {string} with {}")
	public void theClientCalls(String tool, String arguments) {
		call(tools.get(tool), arguments);
	}

	@When("the client creates {string} with more than the allowed size")
	public void theClientCreatesALargeFile(String path) {
		call(tools.get("fs.create"),
				MAPPER.writeValueAsString(Map.of("path", path, "content", "A".repeat(MAX_FILE_SIZE + 1))));
	}

	private <I, O> void call(McpTool<I, O> tool, String arguments) {
		result = null;
		failure = null;
		try {
			var answer = tool.call(MAPPER.readValue(arguments, tool.inputType()), new TestContext(cancelled));
			result = MAPPER.valueToTree(answer.structured());
		} catch (FsException | CancellationException e) {
			failure = e;
		}
	}

	@Then("the result has {string} at {string}")
	public void theResultHas(String value, String pointer) {
		succeeded();
		assertThat(result.at(pointer).asString("")).isEqualTo(value);
	}

	@Then("the result has the paths {string}")
	public void theResultHasThePaths(String paths) {
		succeeded();
		JsonNode entries = result.has("files") ? result.get("files") : result.get("matches");
		assertThat(entries.valueStream().map(entry -> entry.get("path").asString()))
				.containsExactlyInAnyOrderElementsOf(paths.isEmpty() ? List.of() : Arrays.asList(paths.split(", ")));
	}

	@Then("the call succeeds")
	public void succeeded() {
		assertThat(failure).isNull();
	}

	@Then("access is denied")
	public void accessIsDenied() {
		assertThat(failure).isInstanceOf(FsAccessException.class);
	}

	@Then("the call is cancelled")
	public void theCallIsCancelled() {
		assertThat(failure).isInstanceOf(CancellationException.class);
	}

	@Then("the call fails with {string}")
	public void theCallFailsWith(String text) {
		assertThat(failure).isInstanceOf(FsException.class).hasMessageContaining(text);
		assertThat(failure.getMessage()).doesNotContain(base.toString());
	}

	@Then("the file {string} contains {string}")
	public void theFileContains(String path, String content) {
		assertThat(base.resolve(path)).hasContent(content);
	}

	@Then("the file {string} does not exist")
	public void theFileDoesNotExist(String path) {
		assertThat(base.resolve(path)).doesNotExist();
	}

	private record TestContext(boolean cancelled) implements ToolContext {

		@Override
		public Optional<Principal> principal() {
			return Optional.empty();
		}

		@Override
		public boolean hasScope(String scope) {
			return true;
		}

		@Override
		public ProgressReporter progress() {
			return (progress, total, message) -> {
			};
		}

		@Override
		public CancellationToken cancellation() {
			return new CancellationToken() {
				@Override
				public boolean isCancelled() {
					return cancelled;
				}

				@Override
				public void onCancel(Runnable action) {
				}
			};
		}

		@Override
		public void log(LogLevel level, String logger, Object data) {
		}
	}
}
