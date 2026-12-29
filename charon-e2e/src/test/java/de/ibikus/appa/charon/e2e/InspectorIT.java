package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The command line of the MCP Inspector, the reference test client. Needs Node.js; in CI it is mandatory. */
class InspectorIT {

	private static final String INSPECTOR = "@modelcontextprotocol/inspector@2.21.0";
	private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

	@TempDir
	private Path directory;

	@Test
	void inspectorListsAndCallsTools() throws Exception {
		assumeTrue(System.getenv("CI") != null || nodeIsInstalled(), "npx is not installed");
		try (CharonProcess server = CharonProcess.start(directory, "--mcp.auth.mode=api-key",
				"--mcp.auth.api-key=e2e-key")) {
			JsonNode tools = inspect(server, "tools/list").get("tools");
			assertThat(tools.valueStream().map(tool -> tool.get("name").asString())).contains("ping", "fs.write_file");

			JsonNode result = inspect(server, "tools/call", "--tool-name", "ping");
			assertThat(result.at("/content/0/type").asString()).isEqualTo("text");
			assertThat(result.path("isError").asBoolean(false)).isFalse();
		}
	}

	private JsonNode inspect(CharonProcess server, String method, String... arguments) throws Exception {
		List<String> command = new ArrayList<>(List.of(npx(), "-y", INSPECTOR, "--cli", server.url + "/mcp",
				"--transport", "http", "--header", "Authorization: Bearer e2e-key", "--method", method));
		Collections.addAll(command, arguments);
		Path errors = directory.resolve("inspector.err");
		Path output = directory.resolve("inspector.out");
		Process process = new ProcessBuilder(command).redirectError(errors.toFile()).redirectOutput(output.toFile())
				.start();
		assertThat(process.waitFor(180, TimeUnit.SECONDS)).as("Inspector has ended").isTrue();
		assertThat(process.exitValue()).as(() -> read(errors) + read(output)).isZero();
		return JsonMapper.builder().build().readTree(read(output));
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String npx() {
		return WINDOWS ? "npx.cmd" : "npx";
	}

	private static boolean nodeIsInstalled() throws InterruptedException {
		try {
			return new ProcessBuilder(npx(), "--version").redirectErrorStream(true).start().waitFor() == 0;
		} catch (IOException e) {
			return false;
		}
	}
}
