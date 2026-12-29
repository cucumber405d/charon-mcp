package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GlobTest {

	@ParameterizedTest
	@CsvSource({ "*.md, docs/cv.md, true", "*.md, docs/cv.txt, false", "cv.??, docs/CV.md, true", "**, a/b/c.txt, true",
			"docs/*.md, docs/cv.md, true", "docs/*.md, docs/old/cv.md, false", "docs/**/*.md, docs/cv.md, true",
			"docs/**/*.md, docs/a/b/cv.md, true", "docs/**/cv.md, docs/xcv.md, false", "**/cv.md, cv.md, true",
			"**/cv.md, a/xcv.md, false", "docs/**, docs/a/b.txt, true", "docs/**, other/b.txt, false",
			"a?b/*, a/b/c, false", "a.c, abc, false" })
	void matches(String pattern, String path, boolean expected) {
		assertThat(Glob.matches(pattern, path)).isEqualTo(expected);
	}

	@Test
	void manyWildcardsStayFast() {
		assertTimeoutPreemptively(Duration.ofSeconds(2),
				() -> assertThat(Glob.matches("*a".repeat(100) + "b", "a".repeat(4000))).isFalse());
	}
}
