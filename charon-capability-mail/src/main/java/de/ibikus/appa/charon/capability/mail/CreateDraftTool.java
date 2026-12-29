package de.ibikus.appa.charon.capability.mail;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;

/** {@code mail.create_draft}; off by default. */
final class CreateDraftTool extends MailTool<MailInput, CreateDraftTool.Output> {

	record Output(String folder) {
	}

	private final MailSender sender;

	CreateDraftTool(MailSender sender) {
		super(new ToolDescriptor("mail.create_draft", "Create draft",
				"Saves a mail as a draft in the mailbox. Nobody receives it; the user can edit and send it.", RiskLevel.WRITE)
						.requiring(WRITE_SCOPE),
				MailInput.class, Output.class);
		this.sender = sender;
	}

	@Override
	public ToolResult<Output> call(MailInput input, ToolContext context) {
		return ToolResult.of(new Output(sender.saveDraft(input.toMail())));
	}
}
