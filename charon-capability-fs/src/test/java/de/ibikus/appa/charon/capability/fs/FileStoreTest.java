package de.ibikus.appa.charon.capability.fs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FileStoreTest {

	@TempDir
	Path root;

	private FileStore files;

	@BeforeEach
	void setUp() {
		files = store(root, List.of("txt", "md"));
	}

	private static FileStore store(Path root, List<String> extensions) {
		return new FileStore(List.of(new FsRoot("sandbox", root, true)), 1024, extensions);
	}

	@Test
	void createFileWithAllowedExtensionWorks() throws IOException {
		files.create("sandbox/note.txt", "hello");
		assertEquals("hello", Files.readString(root.resolve("note.txt")));
	}

	@Test
	void extensionCheckIgnoresCase() {
		files.create("sandbox/README.MD", "# title");
		assertEquals("# title", files.readText("sandbox/README.MD"));
	}

	@Test
	void createFileWithForbiddenExtensionIsDenied() {
		assertThrows(FsAccessException.class, () -> files.create("sandbox/evil.exe", "MZ"));
		assertFalse(Files.exists(root.resolve("evil.exe")));
	}

	@Test
	void fileWithoutExtensionIsDenied() {
		assertThrows(FsAccessException.class, () -> files.create("sandbox/Makefile", "all:"));
	}

	@Test
	void readWriteAndDeleteAreDeniedForForbiddenExtension() throws IOException {
		Files.writeString(root.resolve("script.sh"), "echo hi");
		assertThrows(FsAccessException.class, () -> files.readText("sandbox/script.sh"));
		assertThrows(FsAccessException.class, () -> files.write("sandbox/script.sh", "rm -rf /"));
		assertThrows(FsAccessException.class, () -> files.delete("sandbox/script.sh"));
		assertEquals("echo hi", Files.readString(root.resolve("script.sh")));
	}

	@Test
	void emptyAllowListDeniesAllFiles() {
		FileStore strict = store(root, List.of());
		assertThrows(FsAccessException.class, () -> strict.create("sandbox/note.txt", "x"));
	}

	@Test
	void missingFileGivesClientSafeErrorWithoutServerPath() {
		FsException ex = assertThrows(FsException.class, () -> files.readText("sandbox/missing.txt"));
		assertTrue(ex.getMessage().contains("missing.txt"), ex.getMessage());
		assertFalse(ex.getMessage().contains(root.toString()), ex.getMessage());
	}

	@Test
	void createExistingFileGivesClientSafeError() {
		files.create("sandbox/a.txt", "1");
		FsException ex = assertThrows(FsException.class, () -> files.create("sandbox/a.txt", "2"));
		assertFalse(ex.getMessage().contains(root.toString()), ex.getMessage());
	}

	@Test
	void nonUtf8FileIsReportedAsNotText() throws IOException {
		Files.write(root.resolve("binary.txt"), new byte[] { (byte) 0xC3, (byte) 0x28, 0x00, (byte) 0xFF });
		assertThrows(FsException.class, () -> files.readText("sandbox/binary.txt"));
	}

	@Test
	void listFilesReturnsPathsRelativeToRoot() throws IOException {
		Files.createDirectories(root.resolve("docs"));
		Files.writeString(root.resolve("docs/a.txt"), "A");
		List<FileEntry> entries = files.list("sandbox/docs");
		assertEquals(1, entries.size());
		assertEquals("sandbox/docs/a.txt", entries.get(0).path());
	}

	@Test
	void listFilesWorksWithRelativeRootConfiguration() throws IOException {
		// The default configuration uses a relative root (./data/sandbox); listing must not fail on it.
		Path cwd = Path.of("").toAbsolutePath();
		Path relativeRoot = cwd.relativize(root.toAbsolutePath());
		FileStore relative = store(relativeRoot, List.of("txt"));
		Files.writeString(root.resolve("b.txt"), "B");

		List<FileEntry> entries = relative.list("sandbox");

		assertEquals(List.of("sandbox/b.txt"), entries.stream().map(FileEntry::path).toList());
	}

	@Test
	void linksOutOfTheRootAreNeitherListedNorVisited(@TempDir Path outside) throws IOException {
		Files.writeString(outside.resolve("secret.txt"), "secret");
		Symlinks.createOrSkip(root.resolve("link"), outside);
		Symlinks.createOrSkip(root.resolve("link.txt"), outside.resolve("secret.txt"));
		Files.writeString(root.resolve("a.txt"), "a");

		assertEquals(List.of("sandbox/a.txt"), files.list("sandbox").stream().map(FileEntry::path).toList());
		List<String> visited = new ArrayList<>();
		files.walk(".", file -> visited.add(file.path()));
		assertEquals(List.of("sandbox/a.txt"), visited);
	}

	@Test
	void missingRootDoesNotDisturbTheOthers() throws IOException {
		Files.writeString(root.resolve("a.txt"), "a");
		FileStore two = new FileStore(
				List.of(new FsRoot("gone", root.resolve("gone"), true), new FsRoot("sandbox", root, true)), 1024,
				List.of("txt"));

		assertEquals(List.of("sandbox/"), two.list(".").stream().map(FileEntry::path).toList());
		List<String> visited = new ArrayList<>();
		two.walk(".", file -> visited.add(file.path()));
		assertEquals(List.of("sandbox/a.txt"), visited);
		assertThrows(FsNotFoundException.class, () -> two.readText("gone/a.txt"));
	}
}
