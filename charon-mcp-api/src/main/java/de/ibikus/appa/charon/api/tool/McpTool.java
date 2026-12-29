package de.ibikus.appa.charon.api.tool;

/**
 * A tool the model can call. Declaring a bean of this type is enough to publish it: the engine derives the
 * JSON Schemas from the input and output records, validates the arguments and binds them before {@link #call}.
 *
 * @param <I> input; a record whose components carry Jakarta Validation constraints and Jackson descriptions
 * @param <O> structured output; {@link Void} if the tool returns only content
 */
public interface McpTool<I, O> {

	ToolDescriptor descriptor();

	Class<I> inputType();

	/** {@code Void.class} for tools without structured output. */
	Class<O> outputType();

	/**
	 * Runs the tool. Exceptions marked as {@link de.ibikus.appa.charon.api.error.ClientSafeException}, such as
	 * {@link de.ibikus.appa.charon.api.error.ToolException}, pass their message to the model; every other
	 * exception is logged and reported as a generic failure.
	 */
	ToolResult<O> call(I input, ToolContext context);
}
