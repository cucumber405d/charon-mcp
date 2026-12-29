package de.ibikus.appa.charon.capability.mail;

/** Writes mail. A bean of this type replaces the one for IMAP and SMTP. Failures are {@link MailException}s. */
public interface MailSender {

	/** Puts the mail into the folder for drafts; nobody receives it. @return the name of the folder */
	String saveDraft(OutgoingMail mail);

	/** Sends the mail at once. The caller has made sure that a person agrees. */
	void send(OutgoingMail mail);
}
