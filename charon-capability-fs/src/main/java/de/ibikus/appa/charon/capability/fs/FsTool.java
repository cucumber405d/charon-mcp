package de.ibikus.appa.charon.capability.fs;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;

/** What all file tools have in common. */
abstract class FsTool<I, O> implements McpTool<I, O> {

	static final String FILE = "Path of the file, starting with the name of a root, e.g. 'sandbox/docs/cv.md'";
	static final String DIRECTORY = "Directory, starting with the name of a root, e.g. 'sandbox/docs'; '.' for all roots";

	protected final FileStore files;
	private final ToolDescriptor descriptor;
	private final Class<I> input;
	private final Class<O> output;

	FsTool(FileStore files, ToolDescriptor descriptor, Class<I> input, Class<O> output) {
		this.files = files;
		this.descriptor = descriptor;
		this.input = input;
		this.output = output;
	}

	@Override
	public ToolDescriptor descriptor() {
		return descriptor;
	}

	@Override
	public Class<I> inputType() {
		return input;
	}

	@Override
	public Class<O> outputType() {
		return output;
	}
}
