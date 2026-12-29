package de.ibikus.appa.charon.core.tool;

/**
 * Wraps every call of a tool, for example to check permissions or to record it. Interceptors run in the order in
 * which they were given to the {@link ToolInvoker}; the innermost step validates the arguments, runs the tool and
 * turns its failures into a result with {@code isError: true}.
 */
@FunctionalInterface
public interface ToolInterceptor {

	/**
	 * Calls {@link Chain#proceed} to go on, or returns its own result. A thrown
	 * {@link de.ibikus.appa.charon.api.error.McpException} becomes a protocol error.
	 */
	CallToolResult intercept(ToolCall call, Chain chain);

	/** The rest of the pipeline. */
	@FunctionalInterface
	interface Chain {

		CallToolResult proceed(ToolCall call);
	}
}
