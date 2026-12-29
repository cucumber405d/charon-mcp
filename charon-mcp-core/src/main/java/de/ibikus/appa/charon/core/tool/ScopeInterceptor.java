package de.ibikus.appa.charon.core.tool;

import de.ibikus.appa.charon.api.error.McpException;

/** Lets a call pass only if the caller has all scopes the tool requires. */
public final class ScopeInterceptor implements ToolInterceptor {

	@Override
	public CallToolResult intercept(ToolCall call, Chain chain) {
		if (!call.context().hasScopes(call.tool().requiredScopes())) {
			throw McpException.insufficientScope(call.tool().requiredScopes());
		}
		return chain.proceed(call);
	}
}
