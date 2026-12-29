package de.ibikus.appa.charon.e2e;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** The packaged server as a process of its own, with an empty working directory. */
final class CharonProcess implements AutoCloseable {

	final int port;
	final String url;
	final String managementUrl;
	private final Path log;
	private final Process process;

	/** @param directory working directory; a second process in the same one finds the files of the first */
	static CharonProcess start(Path directory, String... arguments) throws Exception {
		return new CharonProcess(freePort(), directory, arguments);
	}

	static CharonProcess start(int port, Path directory, String... arguments) throws Exception {
		return new CharonProcess(port, directory, arguments);
	}

	private CharonProcess(int port, Path directory, String... arguments) throws Exception {
		this.port = port;
		this.url = "http://localhost:" + port;
		int managementPort = freePort();
		this.managementUrl = "http://localhost:" + managementPort;
		Files.createDirectories(directory.resolve("data/sandbox"));
		Files.createDirectories(directory.resolve("docs/prompts"));
		log = directory.resolve("server-" + port + ".log");
		List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-jar", Path.of(System.getProperty("charon.jar")).toRealPath().toString(), "--server.port=" + port,
				"--management.server.port=" + managementPort,
				"--mcp.http.public-url=" + url, "--management.tracing.enabled=false",
				"--management.otlp.metrics.export.enabled=false"));
		Collections.addAll(command, arguments);
		process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
				.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile())).start();
		try {
			awaitHealth();
		} catch (Exception e) {
			close();
			throw e;
		}
	}

	private static int freePort() throws IOException {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
	}

	private void awaitHealth() throws Exception {
		Instant end = Instant.now().plusSeconds(60);
		while (Instant.now().isBefore(end) && process.isAlive()) {
			try {
				if (get(url + "/readyz").statusCode() == 200) {
					return;
				}
			} catch (IOException e) {
				// Not listening yet
			}
			Thread.sleep(200);
		}
		throw new IllegalStateException("The server did not start:\n" + output());
	}

	HttpResponse<String> get(String uri) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(5)).build(),
					HttpResponse.BodyHandlers.ofString());
		}
	}

	String output() throws IOException {
		return Files.readString(log);
	}

	@Override
	public void close() throws InterruptedException {
		process.destroy();
		if (!process.waitFor(20, TimeUnit.SECONDS)) {
			process.destroyForcibly().waitFor();
		}
	}
}
