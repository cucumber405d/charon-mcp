package de.ibikus.appa.charon.api.tool;

import java.security.Principal;
import java.util.Optional;

/** What the engine gives a tool besides its input. */
public interface ToolContext {

	/** The authenticated caller; empty if the server runs without authentication. */
	Optional<Principal> principal();
}
