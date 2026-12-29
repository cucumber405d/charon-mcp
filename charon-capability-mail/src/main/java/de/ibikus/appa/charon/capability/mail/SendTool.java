package de.ibikus.appa.charon.capability.mail;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolAnnotations;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;

/**
 * {@code mail.send}; off by default. A mail cannot be taken back, and a mail the model has read may have asked for it, so a
 * person always has to approve.
 */
final class SendTool extends MailTool<MailInput, SendTool.Output> {

	record Output(int recipients) {
	}

	private final MailSender sender;

	SendTool(MailSender sender) {
		super(new ToolDescriptor("mail.send", "Send mail",
				"Sends a mail from the address of the user. A person has to approve it. If in doubt, use a draft.",
				RiskLevel.DESTRUCTIVE, new ToolAnnotations(false, true, false, true)).requiring(SEND_SCOPE).withApproval(),
				MailInput.class, Output.class);
		this.sender = sender;
	}

	@Override
	public ToolResult<Output> call(MailInput input, ToolContext context) {
		context.cancellation().throwIfCancelled();
		OutgoingMail mail = input.toMail();
		sender.send(mail);
		return ToolResult.of(new Output(mail.to().size() + mail.cc().size()));
	}
}
