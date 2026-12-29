package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.ibikus.appa.charon.sandbox.FileInfo;
import de.ibikus.appa.charon.sandbox.SandboxFileNotFoundException;
import de.ibikus.appa.charon.sandbox.SandboxService;

class FsArgumentResolverTest {

	private final SandboxService sandbox = mock(SandboxService.class);
	private final FsArgumentResolver resolver = new FsArgumentResolver(sandbox, new FsResourceProvider(sandbox));

	@Test
	void readsUriAndPath() {
		when(sandbox.readFile("foo.txt")).thenReturn("foo");
		when(sandbox.readFile("bar.txt")).thenReturn("bar");

		assertThat(resolver.resolve(Map.of("uri", "mcp://fs/foo.txt", "path", "/bar.txt")))
				.isEqualTo(Map.of("resourceText", "foo", "fileContent", "bar"));
	}

	@Test
	void unreadableFileIsLeftOut() {
		when(sandbox.readFile("bad.txt")).thenThrow(new SandboxFileNotFoundException("bad.txt"));

		assertThat(resolver.resolve(Map.of("path", "bad.txt"))).isEmpty();
	}

	@Test
	void includeListAddsTheUrisOfTheDirectory(@TempDir Path dir) throws Exception {
		FileInfo b = FileInfo.fromPath(Files.writeString(dir.resolve("b.txt"), "b"));
		b.setPath("some/b.txt");
		FileInfo a = FileInfo.fromPath(Files.writeString(dir.resolve("a b.txt"), "a"));
		a.setPath("some/a b.txt");
		when(sandbox.listFiles("some")).thenReturn(List.of(b, a));

		assertThat(resolver.resolve(Map.of("listPath", "some", "includeList", true)))
				.isEqualTo(Map.of("resources", "mcp://fs/some/a%20b.txt\nmcp://fs/some/b.txt"));
	}
}
