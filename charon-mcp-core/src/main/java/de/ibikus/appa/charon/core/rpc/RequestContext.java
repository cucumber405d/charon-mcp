package de.ibikus.appa.charon.core.rpc;

import java.security.Principal;
import java.util.Optional;

import de.ibikus.appa.charon.api.tool.ToolContext;

/** What the transport knows about a request besides the message. */
public record RequestContext(Optional<Principal> principal) implements ToolContext {

	public static RequestContext of(Principal principalOrNull) {
		return new RequestContext(Optional.ofNullable(principalOrNull));
	}

	public static RequestContext anonymous() {
		return new RequestContext(Optional.empty());
	}
}
