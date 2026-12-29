package de.ibikus.appa.charon.api.prompt;

import java.util.Map;
import java.util.Set;

/**
 * Derives additional template variables from the arguments of a prompt, for example the text of a file from
 * its path. Every capability brings its own resolvers.
 */
@FunctionalInterface
public interface ArgumentResolver {

	/** @return only the derived variables; empty if this resolver has nothing to add */
	Map<String, Object> resolve(Map<String, Object> arguments);

	/** Scopes a caller needs for the derived variables; without them the resolver is not asked. */
	default Set<String> requiredScopes() {
		return Set.of();
	}
}
