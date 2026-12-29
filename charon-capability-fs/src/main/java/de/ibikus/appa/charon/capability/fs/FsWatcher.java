package de.ibikus.appa.charon.capability.fs;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.resource.ResourceChangeListener;

/**
 * Watches the roots with all their directories, links not followed. Changes within a short time are reported
 * together: one save often causes several events. A failure ends only the watching; the files remain available.
 */
final class FsWatcher implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(FsWatcher.class);
	private static final Duration QUIET_TIME = Duration.ofMillis(200);

	private record Watched(FsRoot root, Path directory) {
	}

	/** What happened during one quiet time. */
	private static final class Changes {
		private boolean list;
		private final Set<String> uris = new TreeSet<>();
	}

	private final FileStore files;
	private final List<ResourceChangeListener> listeners = new CopyOnWriteArrayList<>();
	private final Map<WatchKey, Watched> watched = new HashMap<>();
	private final CountDownLatch ready = new CountDownLatch(1);
	private final WatchService service;

	FsWatcher(FileStore files) throws IOException {
		this.files = files;
		this.service = FileSystems.getDefault().newWatchService();
	}

	void addListener(ResourceChangeListener listener) {
		listeners.add(listener);
	}

	/** Starts in the background, because registering a large tree takes time. */
	void start() {
		Thread.ofPlatform().daemon().name("charon-fs-watcher").start(this::run);
	}

	boolean awaitReady(Duration timeout) throws InterruptedException {
		return ready.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
	}

	@Override
	public void close() throws IOException {
		service.close();
	}

	private void run() {
		try {
			for (FsRoot root : files.roots()) {
				if (root.isAvailable()) {
					register(root, root.realPath(), null);
				}
			}
			ready.countDown();
			while (true) {
				report(collect(service.take()));
			}
		} catch (ClosedWatchServiceException e) {
			log.debug("Watching has ended");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException | RuntimeException e) {
			log.warn("Changes of files are no longer reported to clients", e);
		}
	}

	private Changes collect(WatchKey first) throws InterruptedException, IOException {
		Changes changes = new Changes();
		long end = System.nanoTime() + QUIET_TIME.toNanos();
		for (WatchKey key = first; key != null; key = service.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS)) {
			Watched directory = watched.get(key);
			for (WatchEvent<?> event : key.pollEvents()) {
				if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
					log.warn("Too many changes at once; some are not reported");
					changes.list = true;
				} else if (directory != null) {
					add(changes, directory, event);
				}
			}
			if (!key.reset()) {
				watched.remove(key);
			}
		}
		return changes;
	}

	private void add(Changes changes, Watched parent, WatchEvent<?> event) throws IOException {
		Path path = parent.directory().resolve((Path) event.context());
		if (FileStore.isTemporary(path)) {
			return;
		}
		if (event.kind() != StandardWatchEventKinds.ENTRY_MODIFY) {
			changes.list = true;
		}
		if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
				&& Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
			register(parent.root(), path, changes);
		} else {
			addFile(changes, parent.root(), path);
		}
	}

	private void addFile(Changes changes, FsRoot root, Path file) {
		if (files.isAllowed(file)) {
			String relative = root.realPath().relativize(file).toString().replace('\\', '/');
			changes.uris.add(FsUris.toUri(root.name() + "/" + relative));
		}
	}

	/** @param changes receives the files that were already in a new directory; {@code null} at the start */
	private void register(FsRoot root, Path start, Changes changes) throws IOException {
		Files.walkFileTree(start, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
				watched.put(directory.register(service, StandardWatchEventKinds.ENTRY_CREATE,
						StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE),
						new Watched(root, directory));
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
				if (changes != null) {
					addFile(changes, root, file);
				}
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException e) {
				return FileVisitResult.CONTINUE;
			}
		});
	}

	private void report(Changes changes) {
		for (ResourceChangeListener listener : listeners) {
			try {
				if (changes.list) {
					listener.listChanged();
				}
				changes.uris.forEach(listener::updated);
			} catch (RuntimeException e) {
				log.warn("Reporting a change failed", e);
			}
		}
	}
}
