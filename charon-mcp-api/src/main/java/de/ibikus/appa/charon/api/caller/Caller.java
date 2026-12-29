package de.ibikus.appa.charon.api.caller;

import java.security.Principal;
import java.util.Collection;
import java.util.Optional;

/** The client on whose behalf the server works. */
public interface Caller {

	/** For a server without authentication: no identity, every scope. */
	Caller UNRESTRICTED = new Caller() {
		@Override
		public Optional<Principal> principal() {
			return Optional.empty();
		}

		@Override
		public boolean hasScope(String scope) {
			return true;
		}
	};

	/** The authenticated caller; empty if the server runs without authentication. */
	Optional<Principal> principal();

	/** Whether the caller was granted this scope, e.g. {@code files:read}. */
	boolean hasScope(String scope);

	default boolean hasScopes(Collection<String> scopes) {
		return scopes.stream().allMatch(this::hasScope);
	}
}
