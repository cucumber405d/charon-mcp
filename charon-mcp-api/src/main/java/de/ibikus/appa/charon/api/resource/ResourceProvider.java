package de.ibikus.appa.charon.api.resource;

import java.util.List;
import java.util.Set;

import de.ibikus.appa.charon.api.content.ResourceContents;

/** A source of resources. The engine routes {@code resources/read} to the provider that owns the URI. */
public interface ResourceProvider {

	/** The part all URIs of this provider start with, e.g. {@code charon-fs://}. */
	String uriPrefix();

	/**
	 * Scopes a caller needs to read these resources. Without them the resources are not listed either, because
	 * their names are data too.
	 */
	default Set<String> requiredScopes() {
		return Set.of();
	}

	/** The resources the client can discover with {@code resources/list}, in any order. */
	List<ResourceDescriptor> list();

	/** Templates for resources that are not listed one by one. */
	default List<ResourceTemplate> templates() {
		return List.of();
	}

	/**
	 * Reads a resource.
	 *
	 * @throws de.ibikus.appa.charon.api.error.McpException {@code resourceNotFound} if there is no such resource
	 */
	List<ResourceContents> read(String uri);

	/** Whether this provider notices changes and calls the listeners of {@link #onChange}. */
	default boolean reportsChanges() {
		return false;
	}

	/** Registers a listener for changes; ignored by providers that do not report them. */
	default void onChange(ResourceChangeListener listener) {
	}

	/**
	 * One URI for all spellings of the same resource, so that a subscription finds its changes.
	 *
	 * @throws de.ibikus.appa.charon.api.error.McpException if the URI is malformed
	 */
	default String canonicalUri(String uri) {
		return uri;
	}
}
