package de.ibikus.appa.charon.capability.mail;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolAnnotations;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;

/** What all mail tools have in common. */
abstract class MailTool<I, O> implements McpTool<I, O> {

	static final String READ_SCOPE = "mail:read";
	static final String WRITE_SCOPE = "mail:write";
	static final String SEND_SCOPE = "mail:send";

	private final ToolDescriptor descriptor;
	private final Class<I> input;
	private final Class<O> output;

	MailTool(ToolDescriptor descriptor, Class<I> input, Class<O> output) {
		this.descriptor = descriptor;
		this.input = input;
		this.output = output;
	}

	/** Mails come from the outside world, hence open-world even for reading. */
	static ToolDescriptor reading(String name, String title, String description) {
		return new ToolDescriptor(name, title, description, RiskLevel.READ, new ToolAnnotations(true, false, true, true))
				.requiring(READ_SCOPE);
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
