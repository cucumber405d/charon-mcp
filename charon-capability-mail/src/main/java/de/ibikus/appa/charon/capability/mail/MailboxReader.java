package de.ibikus.appa.charon.capability.mail;

import java.util.List;

/**
 * Reads a mailbox without changing it, not even the mark for unread mails. A bean of this type replaces the one for IMAP.
 * Failures are {@link MailException}s.
 */
public interface MailboxReader {

	/** @param total number of all hits */
	record Hits(List<MailSummary> mails, int total) {
	}

	/** The released folders; there is at least one. No other method gives access to further ones. */
	List<String> folders();

	/** The newest hits first. */
	Hits search(MailQuery query);

	MailMessage read(String folder, long uid);

	/** The conversation this mail belongs to, from all released folders, oldest first. At least the mail itself. */
	List<MailMessage> thread(String folder, long uid);
}
