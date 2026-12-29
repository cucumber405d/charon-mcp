package de.ibikus.appa.charon.capability.fs;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.ibikus.appa.charon.api.resource.ResourceChangeListener;

class FsWatcherTest {

	private static final String LIST = "list";

	@TempDir
	Path root;

	private final BlockingQueue<String> changes = new LinkedBlockingQueue<>();
	private FileStore files;
	private FsWatcher watcher;

	@BeforeEach
	void start() throws Exception {
		Files.createDirectories(root.resolve("docs"));
		Files.writeString(root.resolve("docs/a.txt"), "old");
		files = new FileStore(List.of(new FsRoot("gone", root.resolve("gone"), false), new FsRoot("sandbox", root, true)),
				1024, List.of("txt"));
		watcher = new FsWatcher(files);
		watcher.addListener(new ResourceChangeListener() {
			@Override
			public void listChanged() {
				changes.add(LIST);
				throw new IllegalStateException("a failing listener does not end the watching");
			}

			@Override
			public void updated(String uri) {
				changes.add(uri);
			}
		});
		watcher.addListener(new ResourceChangeListener() {
			@Override
			public void listChanged() {
			}

			@Override
			public void updated(String uri) {
				changes.add("second " + uri);
			}
		});
		watcher.start();
		assertThat(watcher.awaitReady(Duration.ofSeconds(10))).isTrue();
	}

	@AfterEach
	void stop() throws Exception {
		watcher.close();
	}

	@Test
	void aChangedFileIsReportedOnceAndTheListIsNot() throws Exception {
		Files.writeString(root.resolve("docs/a.txt"), "new");

		assertThat(next()).isEqualTo("charon-fs://sandbox/docs/a.txt");
		assertThat(next()).isEqualTo("second charon-fs://sandbox/docs/a.txt");
		assertThat(changes.poll(500, TimeUnit.MILLISECONDS)).isNull();
	}

	@Test
	void aNewFileChangesTheList() {
		files.create("sandbox/docs/b.txt", "b");

		awaitChange(LIST);
		awaitChange("second charon-fs://sandbox/docs/b.txt");
	}

	@Test
	void aDeletedFileChangesTheList() {
		files.delete("sandbox/docs/a.txt");

		awaitChange(LIST);
		awaitChange("second charon-fs://sandbox/docs/a.txt");
	}

	@Test
	void newDirectoriesAreWatched() throws Exception {
		Files.createDirectories(root.resolve("x/y"));
		Files.writeString(root.resolve("x/y/c.txt"), "1");
		awaitChange("second charon-fs://sandbox/x/y/c.txt");

		Files.writeString(root.resolve("x/y/c.txt"), "2");
		awaitChange("second charon-fs://sandbox/x/y/c.txt");
	}

	@Test
	void filesOfOtherTypesAreNotNamed() throws Exception {
		Files.writeString(root.resolve("secret.key"), "k");
		files.write("sandbox/docs/a.txt", "new");

		awaitChange("second charon-fs://sandbox/docs/a.txt");
		assertThat(changes).noneMatch(change -> change.contains("secret") || change.contains(".charon-"));
	}

	private String next() throws InterruptedException {
		return changes.poll(10, TimeUnit.SECONDS);
	}

	private void awaitChange(String expected) {
		try {
			String change;
			do {
				change = next();
				assertThat(change).as("waiting for %s", expected).isNotNull();
			} while (!change.equals(expected));
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}
}
