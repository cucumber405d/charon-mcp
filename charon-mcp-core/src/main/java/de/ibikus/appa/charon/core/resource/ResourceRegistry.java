package de.ibikus.appa.charon.core.resource;

import java.util.List;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;

/** All resource providers of the server; routes a URI to the provider that owns its prefix. */
public final class ResourceRegistry {

	private final List<ResourceProvider> providers;

	public ResourceRegistry(List<ResourceProvider> providers) {
		this.providers = List.copyOf(providers);
		for (ResourceProvider a : this.providers) {
			for (ResourceProvider b : this.providers) {
				if (a != b && a.uriPrefix().startsWith(b.uriPrefix())) {
					throw new IllegalStateException(
							"Overlapping resource URI prefixes: " + a.uriPrefix() + " and " + b.uriPrefix());
				}
			}
		}
	}

	public boolean isEmpty() {
		return providers.isEmpty();
	}

	public List<ResourceDescriptor> list() {
		return providers.stream().flatMap(provider -> provider.list().stream()).toList();
	}

	public List<ResourceTemplate> templates() {
		return providers.stream().flatMap(provider -> provider.templates().stream()).toList();
	}

	public List<ResourceContents> read(String uri) {
		return providers.stream().filter(provider -> uri.startsWith(provider.uriPrefix())).findFirst()
				.orElseThrow(() -> McpException.resourceNotFound(uri)).read(uri);
	}
}
