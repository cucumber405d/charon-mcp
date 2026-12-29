package de.ibikus.appa.charon.capability.mail;

import java.util.List;

/**
 * A mail with its text.
 *
 * @param text        plain text; made from HTML if there is nothing else
 * @param truncated   whether {@code text} is only the beginning
 * @param attachments what else the mail contains, without the data
 */
public record MailMessage(MailSummary summary, List<String> cc, String text, boolean truncated,
		List<Attachment> attachments) {

	/** @param size bytes in transfer encoding, {@code -1} if unknown */
	public record Attachment(String name, String mimeType, int size) {
	}

	/** For people and models. */
	String toText() {
		StringBuilder result = new StringBuilder("From: " + summary.from() + "\nTo: " + String.join(", ", summary.to()));
		if (!cc.isEmpty()) {
			result.append("\nCc: ").append(String.join(", ", cc));
		}
		result.append("\nReceived: ").append(summary.received() == null ? "unknown" : summary.received()).append("\nSubject: ").append(summary.subject());
		attachments.forEach(attachment -> result.append("\nAttachment: ").append(attachment.name()).append(" (")
				.append(attachment.mimeType()).append(')'));
		return result.append("\n\n").append(text).append(truncated ? "\n[…]" : "").toString();
	}
}
