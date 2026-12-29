package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.prompt.ArgumentResolver;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.tool.McpTool;

class FsAutoConfigurationTest {

	@TempDir
	Path root;

	private ApplicationContextRunner runner() {
		return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(FsAutoConfiguration.class))
				.withPropertyValues("charon.capabilities.fs.roots.notes.path=" + root);
	}

	@Test
	void providesToolsAndResources() {
		runner().run(context -> {
			assertThat(context.getBeansOfType(McpTool.class).values()).extracting(tool -> tool.descriptor().name())
					.containsExactlyInAnyOrder("fs.list", "fs.stat", "fs.read", "fs.search", "fs.create", "fs.write",
							"fs.move", "fs.delete");
			assertThat(context.getBean(ResourceProvider.class).reportsChanges()).isTrue();
			assertThat(context.getBean(FileStore.class).roots()).singleElement()
					.satisfies(only -> assertThat(only.writable()).isFalse());
		});
	}

	@Test
	void aPropertySwitchesTheCapabilityOff() {
		runner().withPropertyValues("charon.capabilities.fs.enabled=false")
				.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(McpTool.class)
						.doesNotHaveBean(ResourceProvider.class).doesNotHaveBean(CompletionProvider.class)
						.doesNotHaveBean(ArgumentResolver.class));
	}

	@Test
	void watchingCanBeSwitchedOff() {
		runner().withPropertyValues("charon.capabilities.fs.watch=false").run(context -> {
			assertThat(context).doesNotHaveBean(FsWatcher.class);
			assertThat(context.getBean(ResourceProvider.class).reportsChanges()).isFalse();
		});
	}

	@Test
	void startsWithoutRootsAndWithAMissingOne() {
		new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(FsAutoConfiguration.class))
				.run(context -> assertThat(context).hasNotFailed());
		runner().withPropertyValues("charon.capabilities.fs.roots.gone.path=" + root.resolve("gone"))
				.run(context -> assertThat(context).hasNotFailed());
	}
}
