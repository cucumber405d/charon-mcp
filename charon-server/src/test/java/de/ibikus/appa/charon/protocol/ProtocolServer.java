package de.ibikus.appa.charon.protocol;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

import de.ibikus.appa.charon.CharonApplication;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import io.cucumber.java.AfterAll;
import io.cucumber.java.BeforeAll;

/** The real server on a random port, with two additional tools that run long enough to be observed. */
public class ProtocolServer {

	static final Path PROMPTS = directory("mcp-prompts-bdd-");
	static final Path SANDBOX = directory("mcp-sandbox-bdd-");

	/** A permit for each call of {@code test.wait} that has noticed its cancellation. */
	static final Semaphore CANCELLED = new Semaphore(0);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	public static void start() {
		context = new SpringApplicationBuilder(CharonApplication.class, Tools.class).run("--server.port=0", "--management.server.port=0",
				"--mcp.prompts.dir=" + PROMPTS, "--charon.capabilities.fs.roots.sandbox.path=" + SANDBOX, "--mcp.tools.allowed=",
				"--mcp.prompts.reload=true", "--mcp.prompts.reload-interval-seconds=1",
				"--mcp.server.page-size=3", "--mcp.http.keep-alive=200ms");
	}

	@AfterAll
	public static void stop() {
		context.close();
	}

	static int port() {
		return context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
	}

	private static Path directory(String prefix) {
		try {
			return Files.createTempDirectory(prefix);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	public record NoInput() {
	}

	@TestConfiguration
	static class Tools {

		@Bean
		McpTool<NoInput, Void> countTool() {
			return tool("test.count", (input, context) -> {
				for (int step = 1; step <= 3; step++) {
					context.progress().report(step, 3.0, "Step " + step);
				}
				context.progress().report(2, 3.0, "Not increasing: must not be sent");
				context.log(LogLevel.DEBUG, "test", "details");
				context.log(LogLevel.WARNING, "test", "attention");
				return ToolResult.text("counted");
			});
		}

		@Bean
		McpTool<NoInput, Void> waitTool() {
			return tool("test.wait", (input, context) -> {
				CountDownLatch cancelled = new CountDownLatch(1);
				context.cancellation().onCancel(cancelled::countDown);
				context.progress().report(1, null, "Waiting");
				try {
					if (!cancelled.await(15, TimeUnit.SECONDS)) {
						return ToolResult.text("never cancelled");
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				CANCELLED.release();
				context.cancellation().throwIfCancelled();
				return ToolResult.text("not reached");
			});
		}

		private static McpTool<NoInput, Void> tool(String name,
				BiFunction<NoInput, ToolContext, ToolResult<Void>> body) {
			return new McpTool<>() {
				@Override
				public ToolDescriptor descriptor() {
					return new ToolDescriptor(name, name, "Test tool", RiskLevel.READ);
				}

				@Override
				public Class<NoInput> inputType() {
					return NoInput.class;
				}

				@Override
				public Class<Void> outputType() {
					return Void.class;
				}

				@Override
				public ToolResult<Void> call(NoInput input, ToolContext context) {
					return body.apply(input, context);
				}
			};
		}
	}
}
