package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import de.ibikus.appa.charon.api.error.McpException;

class FsUrisTest {

	@ParameterizedTest
	@ValueSource(strings = { "a.txt", "docs/my file.md", "a+b.txt", "100%.txt", "Übung/план.txt", "a%20b.txt", "dir/" })
	void pathSurvivesTheRoundTrip(String path) {
		assertThat(FsUris.toPath(FsUris.toUri(path))).isEqualTo(path);
	}

	@ParameterizedTest
	@CsvSource({ "mcp://fs/random.txt, random.txt", "mcp://fs/%20mcp%3A%2F%2Ffs%2Frandom.txt, random.txt",
			"mcp://fs/dir%5Ca.txt, dir/a.txt" })
	void clientVariantsAreNormalized(String uri, String path) {
		assertThat(FsUris.toPath(uri)).isEqualTo(path);
	}

	@Test
	void malformedUrisAreInvalidParams() {
		assertThatThrownBy(() -> FsUris.toPath("mcp://fs/%zz")).isInstanceOf(McpException.class);
		assertThatThrownBy(() -> FsUris.toPath("mcp://fs/")).isInstanceOf(McpException.class);
	}
}
