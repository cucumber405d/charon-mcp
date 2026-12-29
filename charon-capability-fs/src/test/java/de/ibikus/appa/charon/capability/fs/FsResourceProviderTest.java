package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;

class FsResourceProviderTest {

	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0 };

	@TempDir
	Path root;

	private FsResourceProvider resources;

	@BeforeEach
	void setUp() throws Exception {
		Files.createDirectories(root.resolve("docs"));
		Files.writeString(root.resolve("docs/my cv.md"), "# CV");
		Files.write(root.resolve("logo.png"), PNG);
		Files.writeString(root.resolve("script.sh"), "echo");
		resources = new FsResourceProvider(
				new FileStore(List.of(new FsRoot("sandbox", root, false)), 1024, List.of("md", "png")), null);
	}

	@Test
	void listsAllowedFilesOfAllDirectories() {
		assertThat(resources.list()).extracting(ResourceDescriptor::uri)
				.containsExactlyInAnyOrder("charon-fs://sandbox/docs/my%20cv.md", "charon-fs://sandbox/logo.png");
		assertThat(resources.list()).filteredOn(file -> file.uri().endsWith(".md")).singleElement().satisfies(file -> {
			assertThat(file.mimeType()).isEqualTo("text/markdown");
			assertThat(file.size()).isEqualTo(4);
			assertThat(file.annotations().lastModified()).endsWith("Z");
		});
	}

	@Test
	void theListIsLimited() throws Exception {
		for (int i = 0; i < FsResourceProvider.MAX_LISTED; i++) {
			Files.createFile(root.resolve(i + ".md"));
		}
		assertThat(resources.list()).hasSize(FsResourceProvider.MAX_LISTED);
	}

	@Test
	void textIsTextAndBinaryIsBlob() {
		String text = "charon-fs://sandbox/docs/my%20cv.md";
		assertThat(resources.read(text)).containsExactly(ResourceContents.text(text, "text/markdown", "# CV"));
		String image = "charon-fs://sandbox/logo.png";
		assertThat(resources.read(image)).containsExactly(ResourceContents.blob(image, "image/png", PNG));
	}

	@Test
	void missingFileIsResourceNotFound() {
		assertThatThrownBy(() -> resources.read("charon-fs://sandbox/none.md")).isInstanceOf(McpException.class);
	}

	@Test
	void spellingsOfOneUriHaveOneCanonicalForm() {
		assertThat(resources.canonicalUri("charon-fs://sandbox%2Fdocs%2Fmy%20cv.md"))
				.isEqualTo("charon-fs://sandbox/docs/my%20cv.md");
	}
}
