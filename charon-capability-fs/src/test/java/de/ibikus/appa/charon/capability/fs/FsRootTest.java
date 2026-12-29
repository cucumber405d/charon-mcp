package de.ibikus.appa.charon.capability.fs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FsRootTest {

	@TempDir
	Path sandboxRoot;

	@TempDir
	Path outside;

	private static FsRoot createRoot(Path path) {
		return new FsRoot("sandbox", path, true);
	}

	/** Real path of the sandbox root: on Windows the temp dir may contain 8.3 short names. */
	private Path realRoot() throws IOException {
		return sandboxRoot.toRealPath();
	}

	@Test
	void resolvesValidRelativeFilePath() throws IOException {
		FsRoot root = createRoot(sandboxRoot);
		Path result = root.resolve("file.txt");
		assertEquals(realRoot().resolve("file.txt"), result);
	}

	@Test
	void resolvesNestedPathWithNormalization() throws IOException {
		FsRoot root = createRoot(sandboxRoot);
		Path result = root.resolve("folder/../file.txt");
		assertEquals(realRoot().resolve("file.txt"), result);
	}

	@Test
	void resolvesNewFileInExistingSubdirectory() throws IOException {
		Files.createDirectories(sandboxRoot.resolve("docs"));
		FsRoot root = createRoot(sandboxRoot);
		assertEquals(realRoot().resolve("docs/new.txt"), root.resolve("docs/new.txt"));
	}

	@Test
	void rejectsPathTraversalAttempt() {
		FsRoot root = createRoot(sandboxRoot);
		assertThrows(FsAccessException.class, () -> root.resolve("../secret.txt"));
	}

	@Test
	void rejectsAbsolutePath() {
		FsRoot root = createRoot(sandboxRoot);
		Path absPath = sandboxRoot.getRoot().resolve("abs.txt").toAbsolutePath();
		assertThrows(FsAccessException.class, () -> root.resolve(absPath.toString()));
	}

	@Test
	void rejectsSymlinkedDirectoryPointingOutside() throws IOException {
		Files.writeString(outside.resolve("secret.txt"), "TOP SECRET");
		Symlinks.createOrSkip(sandboxRoot.resolve("link"), outside);

		FsRoot root = createRoot(sandboxRoot);

		assertThrows(FsAccessException.class, () -> root.resolve("link/secret.txt"));
		assertThrows(FsAccessException.class, () -> root.resolve("link/new-file.txt"));
	}

	@Test
	void rejectsSymlinkedFilePointingOutside() throws IOException {
		Path secret = Files.writeString(outside.resolve("secret.txt"), "TOP SECRET");
		Symlinks.createOrSkip(sandboxRoot.resolve("innocent.txt"), secret);

		FsRoot root = createRoot(sandboxRoot);

		assertThrows(FsAccessException.class, () -> root.resolve("innocent.txt"));
	}

	@Test
	void rejectsDanglingSymlink() throws IOException {
		Symlinks.createOrSkip(sandboxRoot.resolve("dangling.txt"), outside.resolve("does-not-exist.txt"));

		FsRoot root = createRoot(sandboxRoot);

		assertThrows(FsAccessException.class, () -> root.resolve("dangling.txt"));
	}

	@Test
	void allowsSymlinkThatStaysInsideSandbox() throws IOException {
		Path target = Files.writeString(sandboxRoot.resolve("real.txt"), "ok");
		Symlinks.createOrSkip(sandboxRoot.resolve("alias.txt"), target);

		FsRoot root = createRoot(sandboxRoot);

		assertEquals(realRoot().resolve("real.txt"), root.resolve("alias.txt"));
	}

	@Test
	void errorMessageDoesNotRevealServerPaths() {
		FsRoot root = createRoot(sandboxRoot);
		FsAccessException ex = assertThrows(FsAccessException.class, () -> root.resolve("../secret.txt"));
		assertFalse(ex.getMessage().contains(sandboxRoot.toString()), ex.getMessage());
	}

	@Test
	void namesAreUsableInUris() {
		assertThrows(IllegalArgumentException.class, () -> new FsRoot("My Files", sandboxRoot, false));
		assertThrows(IllegalArgumentException.class, () -> new FsRoot("..", sandboxRoot, false));
	}
}
