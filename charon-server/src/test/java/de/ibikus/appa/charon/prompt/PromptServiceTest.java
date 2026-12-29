package de.ibikus.appa.charon.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import de.ibikus.appa.charon.api.caller.Caller;
import org.junit.jupiter.api.BeforeEach;
import de.ibikus.appa.charon.api.caller.Caller;
import org.junit.jupiter.api.Test;
import de.ibikus.appa.charon.api.caller.Caller;
import org.junit.jupiter.api.io.TempDir;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.prompt.PromptArgument;
import de.ibikus.appa.charon.api.prompt.PromptDescriptor;
import de.ibikus.appa.charon.api.prompt.PromptMessage;
import de.ibikus.appa.charon.api.prompt.PromptResult;
import de.ibikus.appa.charon.config.PromptProperties;

class PromptServiceTest {

	@TempDir
	private Path directory;

	private final AtomicBoolean resolverCalled = new AtomicBoolean();
	private PromptService service;

	@BeforeEach
	void setUp() throws Exception {
		Files.writeString(directory.resolve("greet.yaml"), """
				name: greet
				description: Greets
				inputSchema:
				  type: object
				  properties:
				    who:
				      type: string
				      description: Whom to greet
				    times:
				      type: integer
				      minimum: 1
				  required: [who]
				messagesTemplate:
				  - role: system
				    content: "Be polite"
				  - role: assistant
				    content: "Hello {{who}}, {{times}} times, {{derived}}"
				""");
		PromptProperties properties = new PromptProperties();
		properties.setDir(directory.toString());
		PromptLoader loader = new PromptLoader(properties);
		loader.loadAll();
		service = new PromptService(loader, List.of(arguments -> {
			resolverCalled.set(true);
			return Map.of("derived", "times is " + arguments.get("times").getClass().getSimpleName());
		}), new PromptTemplateRenderer(), new PromptArgumentsValidator());
	}

	@Test
	void listDescribesArgumentsInTheOrderOfTheFile() {
		assertThat(service.list()).containsExactly(new PromptDescriptor("greet", null, "Greets",
				List.of(new PromptArgument("who", "Whom to greet", true), new PromptArgument("times", null, false))));
	}

	@Test
	void getConvertsResolvesAndRenders() {
		PromptResult result = service.get("greet", Map.of("who", "Dante", "times", "3"), Caller.UNRESTRICTED).orElseThrow();

		assertThat(result.messages()).containsExactly(
				new PromptMessage(PromptMessage.Role.USER, Content.text("Be polite")),
				new PromptMessage(PromptMessage.Role.ASSISTANT, Content.text("Hello Dante, 3 times, times is Long")));
	}

	@Test
	void invalidArgumentsStopBeforeTheResolvers() {
		assertThatThrownBy(() -> service.get("greet", Map.of("times", "0"), Caller.UNRESTRICTED)).isInstanceOf(PromptValidationException.class)
				.hasMessageContaining("who").hasMessageContaining("times");
		assertThat(resolverCalled).isFalse();
	}

	@Test
	void unknownPromptIsLeftToOtherProviders() {
		assertThat(service.get("nope", Map.of(), Caller.UNRESTRICTED)).isEmpty();
	}
}
