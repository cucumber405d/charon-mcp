package de.ibikus.mcpserver.sandbox;

import de.ibikus.mcpserver.config.SandboxProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SandboxPathResolverTest {

	@TempDir
	Path sandboxRoot;

	private SandboxPathResolver createResolver(Path root) {
		SandboxProperties props = new SandboxProperties();
		props.setRoot(root);
		props.setMaxFileSizeBytes(1024L);
		props.setAllowedExtensions(List.of("txt"));
		return new SandboxPathResolver(props);
	}

	@Test
	void resolvesValidRelativeFilePath() {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		Path result = resolver.resolve("file.txt");
		assertEquals(sandboxRoot.resolve("file.txt").normalize(), result);
	}

	@Test
	void resolvesNestedPathWithNormalization() {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		Path result = resolver.resolve("folder/../file.txt");
		assertEquals(sandboxRoot.resolve("file.txt").normalize(), result);
	}

	@Test
	void rejectsPathTraversalAttempt() {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		assertThrows(SecurityException.class, () -> resolver.resolve("../secret.txt"));
	}

	@Test
	void rejectsAbsolutePath() {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		Path absPath = sandboxRoot.getRoot().resolve("abs.txt").toAbsolutePath();
		assertThrows(SecurityException.class, () -> resolver.resolve(absPath.toString()));
	}
}
