package de.ibikus.appa.charon.prompt;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;

import tools.jackson.core.JacksonException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import de.ibikus.appa.charon.config.PromptProperties;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Loads PromptDefinition instances from YAML files in a directory configured by {@link PromptProperties}.
 *
 * Behavior:
 * - Reads all files with extensions .yml and .yaml from the configured directory.
 * - Parses each file with Jackson YAML into {@link PromptDefinition}.
 * - Validates required fields: name, inputSchema, messagesTemplate.
 * - Stores definitions in-memory in a Map<String, PromptDefinition> mapped by name.
 * - Provides atomic reload: the internal map reference is replaced in a single assignment.
 * - If failFast is true, throws on the first error; otherwise logs and skips bad files.
 * - If PromptProperties.reload==true a background periodic reload starts.
 */
@Component
public class PromptLoader {

    private static final Logger log = LoggerFactory.getLogger(PromptLoader.class);

    private final PromptProperties promptProperties;
    private final ObjectMapper yamlMapper;

    /**
     * Volatile so readers always see the latest map after an atomic assignment.
     */
    private volatile Map<String, PromptDefinition> definitions = Collections.emptyMap();

    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private ScheduledExecutorService scheduler;

    public PromptLoader(PromptProperties promptProperties) {
        this.promptProperties = promptProperties;
        this.yamlMapper = new ObjectMapper(new YAMLFactory());
    }

    @PostConstruct
    void init() {
        // initial load (in Spring lifecycle)
        try {
            loadAll();
        } catch (RuntimeException e) {
            // if failFast is true, loadAll may throw; let it propagate to fail app startup
            if (promptProperties.isFailFast()) {
                throw e;
            }
            log.warn("Initial load failed but failFast=false: {}", e.getMessage());
        }

        if (promptProperties.isReload()) {
            int interval = Math.max(1, promptProperties.getReloadIntervalSeconds());
            // start periodic reload with configured interval
            scheduler = new ScheduledThreadPoolExecutor(1);
            scheduler.scheduleWithFixedDelay(() -> {
                try {
                    loadAll();
                } catch (Exception ex) {
                    // don't let scheduler thread die; log and continue
                    log.error("Scheduled prompt reload failed: {}", ex.getMessage(), ex);
                }
            }, interval, interval, TimeUnit.SECONDS);
            log.info("PromptLoader periodic reload scheduled (every {}s)", interval);
        }
    }

    @PreDestroy
    void shutdown() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /** Registers a listener that is called after a reload has changed the prompts. */
    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    /**
     * Loads all prompt YAML files and replaces the internal map atomically.
     *
     * @return unmodifiable map of loaded prompt definitions
     */
    public Map<String, PromptDefinition> loadAll() {
        String dir = promptProperties.getDir();
        boolean failFast = promptProperties.isFailFast();

        if (dir == null || dir.trim().isEmpty()) {
            String msg = "Prompt directory (mcp.prompts.dir) is not configured";
            if (failFast) {
                throw new IllegalStateException(msg);
            } else {
                log.warn(msg);
                this.definitions = Collections.emptyMap();
                return this.definitions;
            }
        }

        Path dirPath = Paths.get(dir);
        if (!Files.exists(dirPath) || !Files.isDirectory(dirPath)) {
            String msg = "Prompt directory does not exist or is not a directory: " + dirPath.toAbsolutePath();
            // Restore failFast semantics: throw when configured to fail fast, otherwise log and return empty map.
            if (failFast) {
                throw new IllegalStateException(msg);
            } else {
                log.warn(msg);
                this.definitions = Collections.emptyMap();
                return this.definitions;
            }
        }

        Map<String, PromptDefinition> newMap = new HashMap<>();

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dirPath, entry -> {
            String n = entry.getFileName().toString().toLowerCase();
            return Files.isRegularFile(entry) && (n.endsWith(".yml") || n.endsWith(".yaml"));
        })) {
            // Sort by file name: "first wins" for duplicate names must not depend on the OS directory order
            List<Path> files = new ArrayList<>();
            stream.forEach(files::add);
            files.sort(Comparator.comparing(f -> f.getFileName().toString()));
            for (Path file : files) {
                try (InputStream is = Files.newInputStream(file)) {
                    PromptDefinition def = yamlMapper.readValue(is, PromptDefinition.class);
                    // validate required fields
                    String validationError = validate(def);
                    if (validationError != null) {
                        String msg = "Validation failed for file " + file.getFileName() + ": " + validationError;
                        if (failFast) {
                            throw new IllegalStateException(msg);
                        } else {
                            log.warn(msg);
                            continue;
                        }
                    }

                    String name = def.getName();
                    if (newMap.containsKey(name)) {
                        String msg = "Duplicate prompt name '" + name + "' found in file " + file.getFileName();
                        if (failFast) {
                            throw new IllegalStateException(msg);
                        } else {
                            log.warn(msg + " - skipping");
                            continue;
                        }
                    }

                    newMap.put(name, def);
                    log.debug("Loaded prompt '{}' from {}", name, file.getFileName());
                } catch (IOException | JacksonException e) {
                    // Jackson 3 exceptions are unchecked and no longer IOExceptions
                    String msg = "Failed to read/parse prompt file: " + file.getFileName() + " -> " + e.getMessage();
                    if (failFast) {
                        throw new IllegalStateException(msg, e);
                    } else {
                        log.warn(msg, e);
                    }
                }
            }
        } catch (IOException e) {
            String msg = "Failed to list prompt directory: " + dirPath.toAbsolutePath() + " -> " + e.getMessage();
            if (failFast) {
                throw new IllegalStateException(msg, e);
            } else {
                log.warn(msg, e);
                this.definitions = Collections.emptyMap();
                return this.definitions;
            }
        }

        // Atomic replace
        boolean changed = !newMap.equals(this.definitions);
        this.definitions = Collections.unmodifiableMap(newMap);
        if (changed) {
            log.info("Loaded {} prompt(s) from {}", newMap.size(), dirPath.toAbsolutePath());
            listeners.forEach(Runnable::run);
        }
        return this.definitions;
    }

    private String validate(PromptDefinition def) {
        if (def == null) return "definition is null";
        if (def.getName() == null || def.getName().trim().isEmpty()) return "missing 'name'";
        if (def.getInputSchema() == null) return "missing 'inputSchema'";
        if (def.getMessagesTemplate() == null || def.getMessagesTemplate().isEmpty()) return "missing or empty 'messagesTemplate'";
        return null;
    }

    /**
     * Thread-safe read of a prompt definition by name. Returns null if not found.
     */
    public PromptDefinition getByName(String name) {
        if (name == null) return null;
        return definitions.get(name);
    }

    /**
     * Returns an unmodifiable view of all loaded definitions. Never null.
     */
    public Map<String, PromptDefinition> getAll() {
        return definitions;
    }
}
