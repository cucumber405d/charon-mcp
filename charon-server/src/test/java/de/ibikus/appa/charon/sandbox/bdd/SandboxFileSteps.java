package de.ibikus.appa.charon.sandbox.bdd;

import de.ibikus.appa.charon.config.SandboxProperties;
import de.ibikus.appa.charon.sandbox.FileInfo;
import de.ibikus.appa.charon.sandbox.SandboxPathResolver;
import de.ibikus.appa.charon.sandbox.SandboxService;
import de.ibikus.appa.charon.sandbox.SandboxServiceImpl;
import io.cucumber.java.Before;
import io.cucumber.java.en.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SandboxFileSteps {

	@TempDir
	Path sandboxRoot;

	private SandboxService sandboxService;
	private String lastReadContent;
	private Exception lastException;
	private List<FileInfo> listedFiles;

	@Before
	public void setUp() throws IOException {

		sandboxRoot = Files.createTempDirectory("mcp-sandbox-");

		SandboxProperties props = new SandboxProperties();
		props.setRoot(sandboxRoot);
		props.setMaxFileSizeBytes(10_000);
		props.setAllowedExtensions(List.of("txt", "md"));

		SandboxPathResolver resolver = new SandboxPathResolver(props);
		sandboxService = new SandboxServiceImpl(resolver, props);
	}

	@Given("an empty sandbox")
	public void an_empty_sandbox() {
		assertNotNull(sandboxRoot, "Sandbox root must be initialized");
		assertTrue(Files.exists(sandboxRoot));
	}

	@When("I create a file {string} with content {string}")
	public void i_create_a_file_with_content(String fileName, String content) {
		try {
			sandboxService.createFile(fileName, content);
		} catch (Exception e) {
			throw new RuntimeException("Failed to create file: " + fileName, e);
		}
	}

	@When("I read the file {string}")
	public void i_read_the_file(String fileName) {
		try {
			lastReadContent = sandboxService.readFile(fileName);
		} catch (Exception e) {
			throw new RuntimeException("Failed to read file: " + fileName, e);
		}
	}

	@Then("the content should be {string}")
	public void the_content_should_be(String expectedContent) {
		assertEquals(expectedContent, lastReadContent);
	}

	@When("I delete the file {string}")
	public void i_delete_the_file(String fileName) {
		try {
			sandboxService.deleteFile(fileName);
		} catch (Exception e) {
			throw new RuntimeException("Failed to delete file: " + fileName, e);
		}
	}

	@Then("the file {string} should not exist")
	public void the_file_should_not_exist(String fileName) {
		Path file = sandboxRoot.resolve(fileName);
		assertFalse(Files.exists(file));
	}

	@When("I try to read file {string}")
	public void i_try_to_read_file(String path) {
		try {
			sandboxService.readFile(path);
			lastException = null; // если вдруг не упало
		} catch (Exception e) {
			lastException = e;
		}
	}

	@When("I try to create a file {string} with content {string}")
	public void i_try_to_create_a_file_with_content(String fileName, String content) {
		try {
			sandboxService.createFile(fileName, content);
			lastException = null;
		} catch (Exception e) {
			lastException = e;
		}
	}

	@Given("a symbolic link {string} in the sandbox pointing to a directory outside with file {string}")
	public void a_symbolic_link_pointing_outside(String linkName, String fileName) throws IOException {
		Path outside = Files.createTempDirectory("mcp-outside-");
		Files.writeString(outside.resolve(fileName), "TOP SECRET");
		de.ibikus.appa.charon.testsupport.Symlinks.createOrSkip(sandboxRoot.resolve(linkName), outside);
	}

	@Then("access should be denied")
	public void access_should_be_denied() {
		assertNotNull(lastException, "Expected an exception but none was thrown");
		assertTrue(lastException instanceof SecurityException,
				"Expected SecurityException but got: " + lastException.getClass());
	}

	@Given("a file {string} with content {string}")
	public void a_file_with_content(String fileName, String content) {
		try {
			sandboxService.createFile(fileName, content);
		} catch (Exception e) {
			lastException = e;
		}
	}

	@When("I overwrite the file {string} with content {string}")
	public void i_overwrite_the_file_with_content(String fileName, String content) {
		try {
			sandboxService.writeFile(fileName, content);
		} catch (Exception e) {
			lastException = e;
		}
	}

	@When("I try to create a file {string} larger than allowed size")
	public void i_try_to_create_large_file(String fileName) {
		try {
			// Генерируем контент больше maxFileSizeBytes (у нас 10_000)
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < 11_000; i++) {
				sb.append('A');
			}

			sandboxService.createFile(fileName, sb.toString());
			lastException = null;
		} catch (Exception e) {
			lastException = e;
		}
	}

	@When("I list files in the sandbox root")
	public void i_list_files_in_the_sandbox_root() {
		try {
			listedFiles = sandboxService.listFiles(".");
		} catch (Exception e) {
			lastException = e;
		}
	}
	
	@Then("I should see files {string} and {string}")
	public void i_should_see_files(String first, String second) {
	    assertNotNull(listedFiles, "Listed files must not be null");

	    List<String> names = listedFiles.stream()
	            .map(FileInfo::getName)
	            .toList();

	    assertTrue(names.contains(first), "Expected file not found: " + first);
	    assertTrue(names.contains(second), "Expected file not found: " + second);
	}

}
