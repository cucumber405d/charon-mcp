package de.ibikus.appa.charon.testsupport;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Test helper for symbolic links. */
public final class Symlinks {

	private Symlinks() {
	}

	/** Creating symlinks needs extra rights on Windows (developer mode); skip the test there instead of failing. */
	public static void createOrSkip(Path link, Path target) {
		try {
			Files.createSymbolicLink(link, target);
		} catch (IOException | UnsupportedOperationException e) {
			assumeTrue(false, "Symbolic links are not supported here: " + e.getMessage());
		}
	}
}
