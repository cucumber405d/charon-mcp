package de.ibikus.appa.charon.capability.fs;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.api.prompt.ArgumentResolver;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.sandbox.SandboxService;

/**
 * Gives prompts access to files:
 * <ul>
 * <li>{@code uri} → {@code resourceText}: text of the resource</li>
 * <li>{@code path} → {@code fileContent}: text of the file</li>
 * <li>{@code includeList=true} with {@code listPath} or {@code path} → {@code resources}: URIs of the entries of
 * that directory, one per line</li>
 * </ul>
 * A value that cannot be read is left out.
 */
@Component
class FsArgumentResolver implements ArgumentResolver {

	private static final Logger log = LoggerFactory.getLogger(FsArgumentResolver.class);

	private final SandboxService sandbox;
	private final FsResourceProvider resources;

	FsArgumentResolver(SandboxService sandbox, FsResourceProvider resources) {
		this.sandbox = sandbox;
		this.resources = resources;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(FsScopes.READ);
	}

	@Override
	public Map<String, Object> resolve(Map<String, Object> arguments) {
		Map<String, Object> derived = new HashMap<>();
		if (arguments.get("uri") instanceof String uri && !uri.isBlank()) {
			put(derived, "resourceText", () -> resources.readText(uri));
		}
		String path = path(arguments.get("path"));
		if (!path.isBlank()) {
			put(derived, "fileContent", () -> sandbox.readFile(path));
		}
		if (Boolean.TRUE.equals(arguments.get("includeList"))) {
			String listPath = arguments.containsKey("listPath") ? path(arguments.get("listPath")) : path;
			if (!listPath.isBlank()) {
				put(derived, "resources", () -> resources.list(listPath).stream().map(ResourceDescriptor::uri).sorted()
						.collect(Collectors.joining("\n")));
			}
		}
		return derived;
	}

	private static void put(Map<String, Object> derived, String name, Supplier<String> value) {
		try {
			derived.put(name, value.get());
		} catch (RuntimeException e) {
			log.warn("Cannot derive prompt argument '{}': {}", name, e.getMessage());
		}
	}

	private static String path(Object value) {
		return value == null ? "" : value.toString().trim().replace('\\', '/').replaceFirst("^/+", "");
	}
}
