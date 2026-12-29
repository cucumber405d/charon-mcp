package de.ibikus.appa.charon.sandbox;

import de.ibikus.appa.charon.config.SandboxProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SandboxServiceImplTest {

	@TempDir
	Path root;

	private SandboxServiceImpl service;

	@BeforeEach
	void setUp() {
		SandboxProperties props = new SandboxProperties();
		props.setRoot(root);
		props.setMaxFileSizeBytes(1024);
		props.setAllowedExtensions(List.of("txt", "md"));
		service = new SandboxServiceImpl(new SandboxPathResolver(props), props);
	}

	@Test
	void createFileWithAllowedExtensionWorks() throws IOException {
		service.createFile("note.txt", "hello");
		assertEquals("hello", Files.readString(root.resolve("note.txt")));
	}

	@Test
	void extensionCheckIgnoresCase() {
		service.createFile("README.MD", "# title");
		assertEquals("# title", service.readFile("README.MD"));
	}

	@Test
	void createFileWithForbiddenExtensionIsDenied() {
		assertThrows(SecurityException.class, () -> service.createFile("evil.exe", "MZ"));
		assertFalse(Files.exists(root.resolve("evil.exe")));
	}

	@Test
	void fileWithoutExtensionIsDenied() {
		assertThrows(SecurityException.class, () -> service.createFile("Makefile", "all:"));
	}

	@Test
	void readWriteAndDeleteAreDeniedForForbiddenExtension() throws IOException {
		Files.writeString(root.resolve("script.sh"), "echo hi");
		assertThrows(SecurityException.class, () -> service.readFile("script.sh"));
		assertThrows(SecurityException.class, () -> service.writeFile("script.sh", "rm -rf /"));
		assertThrows(SecurityException.class, () -> service.deleteFile("script.sh"));
		assertEquals("echo hi", Files.readString(root.resolve("script.sh")));
	}

	@Test
	void emptyAllowListDeniesAllFiles() {
		SandboxProperties props = new SandboxProperties();
		props.setRoot(root);
		props.setMaxFileSizeBytes(1024);
		props.setAllowedExtensions(List.of());
		SandboxServiceImpl strict = new SandboxServiceImpl(new SandboxPathResolver(props), props);
		assertThrows(SecurityException.class, () -> strict.createFile("note.txt", "x"));
	}

	@Test
	void missingFileGivesClientSafeErrorWithoutServerPath() {
		SandboxFileException ex = assertThrows(SandboxFileException.class, () -> service.readFile("missing.txt"));
		assertTrue(ex.getMessage().contains("missing.txt"), ex.getMessage());
		assertFalse(ex.getMessage().contains(root.toString()), ex.getMessage());
	}

	@Test
	void createExistingFileGivesClientSafeError() {
		service.createFile("a.txt", "1");
		SandboxFileException ex = assertThrows(SandboxFileException.class, () -> service.createFile("a.txt", "2"));
		assertFalse(ex.getMessage().contains(root.toString()), ex.getMessage());
	}

	@Test
	void nonUtf8FileIsReportedAsNotText() throws IOException {
		Files.write(root.resolve("binary.txt"), new byte[] { (byte) 0xC3, (byte) 0x28, 0x00, (byte) 0xFF });
		assertThrows(SandboxFileException.class, () -> service.readFile("binary.txt"));
	}

	@Test
	void listFilesReturnsPathsRelativeToRoot() throws IOException {
		Files.createDirectories(root.resolve("docs"));
		Files.writeString(root.resolve("docs/a.txt"), "A");
		List<FileInfo> files = service.listFiles("docs");
		assertEquals(1, files.size());
		assertEquals("docs/a.txt", files.get(0).getPath());
	}

	@Test
	void listFilesWorksWithRelativeRootConfiguration() throws IOException {
		// The default configuration uses a relative root (./data/sandbox); listing must not fail on it.
		Path cwd = Path.of("").toAbsolutePath();
		Path relativeRoot = cwd.relativize(root.toAbsolutePath());
		SandboxProperties props = new SandboxProperties();
		props.setRoot(relativeRoot);
		props.setMaxFileSizeBytes(1024);
		props.setAllowedExtensions(List.of("txt"));
		SandboxServiceImpl relative = new SandboxServiceImpl(new SandboxPathResolver(props), props);
		Files.writeString(root.resolve("b.txt"), "B");

		List<FileInfo> files = relative.listFiles(".");

		assertEquals(List.of("b.txt"), files.stream().map(FileInfo::getPath).toList());
	}
}
