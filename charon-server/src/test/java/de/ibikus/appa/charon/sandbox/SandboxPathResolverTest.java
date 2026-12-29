package de.ibikus.appa.charon.sandbox;

import de.ibikus.appa.charon.config.SandboxProperties;
import de.ibikus.appa.charon.testsupport.Symlinks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SandboxPathResolverTest {

	@TempDir
	Path sandboxRoot;

	@TempDir
	Path outside;

	private SandboxPathResolver createResolver(Path root) {
		SandboxProperties props = new SandboxProperties();
		props.setRoot(root);
		props.setMaxFileSizeBytes(1024L);
		props.setAllowedExtensions(List.of("txt"));
		return new SandboxPathResolver(props);
	}

	/** Real path of the sandbox root: on Windows the temp dir may contain 8.3 short names. */
	private Path realRoot() throws IOException {
		return sandboxRoot.toRealPath();
	}

	@Test
	void resolvesValidRelativeFilePath() throws IOException {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		Path result = resolver.resolve("file.txt");
		assertEquals(realRoot().resolve("file.txt"), result);
	}

	@Test
	void resolvesNestedPathWithNormalization() throws IOException {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		Path result = resolver.resolve("folder/../file.txt");
		assertEquals(realRoot().resolve("file.txt"), result);
	}

	@Test
	void resolvesNewFileInExistingSubdirectory() throws IOException {
		Files.createDirectories(sandboxRoot.resolve("docs"));
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		assertEquals(realRoot().resolve("docs/new.txt"), resolver.resolve("docs/new.txt"));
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

	@Test
	void rejectsSymlinkedDirectoryPointingOutside() throws IOException {
		Files.writeString(outside.resolve("secret.txt"), "TOP SECRET");
		Symlinks.createOrSkip(sandboxRoot.resolve("link"), outside);

		SandboxPathResolver resolver = createResolver(sandboxRoot);

		assertThrows(SecurityException.class, () -> resolver.resolve("link/secret.txt"));
		assertThrows(SecurityException.class, () -> resolver.resolve("link/new-file.txt"));
	}

	@Test
	void rejectsSymlinkedFilePointingOutside() throws IOException {
		Path secret = Files.writeString(outside.resolve("secret.txt"), "TOP SECRET");
		Symlinks.createOrSkip(sandboxRoot.resolve("innocent.txt"), secret);

		SandboxPathResolver resolver = createResolver(sandboxRoot);

		assertThrows(SecurityException.class, () -> resolver.resolve("innocent.txt"));
	}

	@Test
	void rejectsDanglingSymlink() throws IOException {
		Symlinks.createOrSkip(sandboxRoot.resolve("dangling.txt"), outside.resolve("does-not-exist.txt"));

		SandboxPathResolver resolver = createResolver(sandboxRoot);

		assertThrows(SecurityException.class, () -> resolver.resolve("dangling.txt"));
	}

	@Test
	void allowsSymlinkThatStaysInsideSandbox() throws IOException {
		Path target = Files.writeString(sandboxRoot.resolve("real.txt"), "ok");
		Symlinks.createOrSkip(sandboxRoot.resolve("alias.txt"), target);

		SandboxPathResolver resolver = createResolver(sandboxRoot);

		assertEquals(realRoot().resolve("real.txt"), resolver.resolve("alias.txt"));
	}

	@Test
	void errorMessageDoesNotRevealServerPaths() {
		SandboxPathResolver resolver = createResolver(sandboxRoot);
		SecurityException ex = assertThrows(SecurityException.class, () -> resolver.resolve("../secret.txt"));
		assertFalse(ex.getMessage().contains(sandboxRoot.toString()), ex.getMessage());
	}
}
