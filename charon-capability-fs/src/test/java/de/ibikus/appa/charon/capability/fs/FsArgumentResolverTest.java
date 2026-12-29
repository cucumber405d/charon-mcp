package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class FsArgumentResolverTest {

	private final FileStore files = mock(FileStore.class);
	private final FsArgumentResolver resolver = new FsArgumentResolver(files);

	@Test
	void readsUriAndPath() {
		when(files.readText("foo.txt")).thenReturn("foo");
		when(files.readText("bar.txt")).thenReturn("bar");

		assertThat(resolver.resolve(Map.of("uri", "charon-fs://foo.txt", "path", "bar.txt")))
				.isEqualTo(Map.of("resourceText", "foo", "fileContent", "bar"));
	}

	@Test
	void unreadableFileIsLeftOut() {
		when(files.readText("bad.txt")).thenThrow(new FsNotFoundException("bad.txt"));

		assertThat(resolver.resolve(Map.of("path", "bad.txt"))).isEmpty();
	}

	@Test
	void includeListAddsTheUrisOfTheDirectory() {
		FileEntry a = new FileEntry("some/a b.txt", "a b.txt", false, 1, Instant.EPOCH);
		FileEntry b = new FileEntry("some/b.txt", "b.txt", false, 1, Instant.EPOCH);
		when(files.list("some")).thenReturn(List.of(a, b));

		assertThat(resolver.resolve(Map.of("listPath", "some", "includeList", true)))
				.isEqualTo(Map.of("resources", "charon-fs://some/a%20b.txt\ncharon-fs://some/b.txt"));
	}
}
