package de.ibikus.appa.charon.capability.fs;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.prompt.ArgumentResolver;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.tool.McpTool;

/** Adds the file capability; {@code charon.capabilities.fs.enabled=false} switches it off. */
@AutoConfiguration(beforeName = "de.ibikus.appa.charon.autoconfigure.CharonMcpAutoConfiguration")
@ConditionalOnProperty(name = "charon.capabilities.fs.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(FsProperties.class)
public class FsAutoConfiguration {

	private static final Logger log = LoggerFactory.getLogger(FsAutoConfiguration.class);

	@Bean
	FileStore fsFileStore(FsProperties properties) {
		FileStore files = FileStore.of(properties);
		if (files.roots().isEmpty()) {
			log.warn("charon.capabilities.fs.roots is empty: the file tools have nothing to work on");
		}
		files.roots().stream().filter(root -> !root.isAvailable()).forEach(
				root -> log.warn("The directory of the root '{}' does not exist: {}", root.name(), root.configuredPath()));
		return files;
	}

	@Bean(initMethod = "start")
	@ConditionalOnProperty(name = "charon.capabilities.fs.watch", havingValue = "true", matchIfMissing = true)
	FsWatcher fsWatcher(FileStore files) throws IOException {
		return new FsWatcher(files);
	}

	@Bean
	ResourceProvider fsResources(FileStore files, ObjectProvider<FsWatcher> watcher) {
		return new FsResourceProvider(files, watcher.getIfAvailable());
	}

	@Bean
	CompletionProvider fsPathCompletion(FileStore files) {
		return new FsPathCompletion(files);
	}

	@Bean
	ArgumentResolver fsArgumentResolver(FileStore files) {
		return new FsArgumentResolver(files);
	}

	@Bean
	McpTool<?, ?> fsList(FileStore files) {
		return new ListTool(files);
	}

	@Bean
	McpTool<?, ?> fsStat(FileStore files) {
		return new StatTool(files);
	}

	@Bean
	McpTool<?, ?> fsRead(FileStore files) {
		return new ReadTool(files);
	}

	@Bean
	McpTool<?, ?> fsSearch(FileStore files) {
		return new SearchTool(files);
	}

	@Bean
	McpTool<?, ?> fsCreate(FileStore files) {
		return new CreateTool(files);
	}

	@Bean
	McpTool<?, ?> fsWrite(FileStore files) {
		return new WriteTool(files);
	}

	@Bean
	McpTool<?, ?> fsMove(FileStore files) {
		return new MoveTool(files);
	}

	@Bean
	McpTool<?, ?> fsDelete(FileStore files) {
		return new DeleteTool(files);
	}
}
