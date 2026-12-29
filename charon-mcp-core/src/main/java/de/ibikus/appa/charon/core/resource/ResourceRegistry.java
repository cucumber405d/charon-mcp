package de.ibikus.appa.charon.core.resource;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceChangeListener;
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

	/** The scopes the resources require. */
	public Set<String> scopes() {
		return providers.stream().flatMap(provider -> provider.requiredScopes().stream())
				.collect(Collectors.toUnmodifiableSet());
	}

	/** The resources this caller may read. */
	public List<ResourceDescriptor> list(Caller caller) {
		return providers.stream().filter(provider -> caller.hasScopes(provider.requiredScopes()))
				.flatMap(provider -> provider.list().stream()).toList();
	}

	public List<ResourceTemplate> templates() {
		return providers.stream().flatMap(provider -> provider.templates().stream()).toList();
	}

	/** @throws McpException if there is no such resource or the caller lacks a scope */
	public List<ResourceContents> read(String uri, Caller caller) {
		return provider(uri, caller).read(uri);
	}

	/** Whether at least one provider notices changes. */
	public boolean reportsChanges() {
		return providers.stream().anyMatch(ResourceProvider::reportsChanges);
	}

	public void onChange(ResourceChangeListener listener) {
		providers.forEach(provider -> provider.onChange(listener));
	}

	/** The URI under which changes of this resource are reported; same errors as {@link #read}. */
	public String canonicalUri(String uri, Caller caller) {
		return provider(uri, caller).canonicalUri(uri);
	}

	/** Like {@link #canonicalUri}, but empty if nobody notices changes of this resource. */
	public Optional<String> observableUri(String uri, Caller caller) {
		ResourceProvider provider = provider(uri, caller);
		return provider.reportsChanges() ? Optional.of(provider.canonicalUri(uri)) : Optional.empty();
	}

	private ResourceProvider provider(String uri, Caller caller) {
		ResourceProvider provider = providers.stream().filter(p -> uri.startsWith(p.uriPrefix())).findFirst()
				.orElseThrow(() -> McpException.resourceNotFound(uri));
		if (!caller.hasScopes(provider.requiredScopes())) {
			throw McpException.insufficientScope(provider.requiredScopes());
		}
		return provider;
	}
}
